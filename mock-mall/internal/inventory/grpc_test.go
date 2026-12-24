package inventory

import (
	"context"
	"net"
	"path/filepath"
	"slices"
	"testing"

	"google.golang.org/grpc"
	"google.golang.org/grpc/codes"
	"google.golang.org/grpc/credentials/insecure"
	healthpb "google.golang.org/grpc/health/grpc_health_v1"
	reflectionpb "google.golang.org/grpc/reflection/grpc_reflection_v1"
	"google.golang.org/grpc/status"
	"google.golang.org/grpc/test/bufconn"

	mallv1 "tako-j/mock-mall/gen/mall/v1"
)

func startTestGRPC(t *testing.T) (*grpc.ClientConn, mallv1.InventoryServiceClient) {
	t.Helper()
	store, err := LoadStore(filepath.Join("..", "..", "data", "inventory.json"))
	if err != nil {
		t.Fatalf("LoadStore: %v", err)
	}
	lis := bufconn.Listen(1024 * 1024)
	srv := NewGRPCServer(store)
	go func() { _ = srv.Serve(lis) }()
	t.Cleanup(func() {
		srv.Stop()
		_ = lis.Close()
	})

	conn, err := grpc.NewClient(
		"passthrough:///bufnet",
		grpc.WithContextDialer(func(ctx context.Context, _ string) (net.Conn, error) {
			return lis.DialContext(ctx)
		}),
		grpc.WithTransportCredentials(insecure.NewCredentials()),
	)
	if err != nil {
		t.Fatalf("NewClient: %v", err)
	}
	t.Cleanup(func() { _ = conn.Close() })
	return conn, mallv1.NewInventoryServiceClient(conn)
}

func TestInventoryGRPC(t *testing.T) {
	conn, client := startTestGRPC(t)
	ctx := context.Background()

	// 1. 低库存过滤
	low, err := client.ListInventory(ctx, &mallv1.ListInventoryRequest{LowStock: true})
	if err != nil {
		t.Fatalf("ListInventory: %v", err)
	}
	if low.GetPage().GetTotal() == 0 {
		t.Fatalf("expected low stock items")
	}

	// 2. 按 SKU 查询汇总
	before, err := client.GetSKUStock(ctx, &mallv1.GetSKUStockRequest{Sku: "SKU-1003"})
	if err != nil {
		t.Fatalf("GetSKUStock: %v", err)
	}
	if before.GetTotalAvailable() <= 0 || len(before.GetWarehouses()) == 0 {
		t.Fatalf("unexpected stock: %+v", before)
	}

	// 3. 预占 -> 释放 -> 重复释放冲突
	rsv, err := client.ReserveInventory(ctx, &mallv1.ReserveInventoryRequest{
		Sku:      "SKU-1003",
		Quantity: 3,
	})
	if err != nil {
		t.Fatalf("ReserveInventory: %v", err)
	}
	if rsv.GetStatus() != ReservationReserved || rsv.GetReservationId() == "" {
		t.Fatalf("unexpected reservation: %+v", rsv)
	}

	rel, err := client.ReleaseReservation(ctx, &mallv1.ReleaseReservationRequest{
		ReservationId: rsv.GetReservationId(),
	})
	if err != nil {
		t.Fatalf("ReleaseReservation: %v", err)
	}
	if rel.GetStatus() != ReservationReleased {
		t.Fatalf("expected RELEASED, got %s", rel.GetStatus())
	}

	if _, err := client.ConfirmReservation(ctx, &mallv1.ConfirmReservationRequest{
		ReservationId: rsv.GetReservationId(),
	}); status.Code(err) != codes.FailedPrecondition {
		t.Fatalf("expected FailedPrecondition on released reservation, got %v", err)
	}

	// 4. 库存不足与非法参数
	if _, err := client.ReserveInventory(ctx, &mallv1.ReserveInventoryRequest{
		Sku:      "SKU-1003",
		Quantity: 999999,
	}); status.Code(err) != codes.FailedPrecondition {
		t.Fatalf("expected FailedPrecondition on insufficient stock, got %v", err)
	}
	if _, err := client.ReserveInventory(ctx, &mallv1.ReserveInventoryRequest{
		Sku:      "SKU-1003",
		Quantity: 0,
	}); status.Code(err) != codes.InvalidArgument {
		t.Fatalf("expected InvalidArgument on quantity=0, got %v", err)
	}

	// 5. Health 检查
	hc, err := healthpb.NewHealthClient(conn).Check(ctx, &healthpb.HealthCheckRequest{Service: "inventory"})
	if err != nil || hc.GetStatus() != healthpb.HealthCheckResponse_SERVING {
		t.Fatalf("health check failed: resp=%v err=%v", hc, err)
	}

	// 6. Server Reflection 检查
	refStream, err := reflectionpb.NewServerReflectionClient(conn).ServerReflectionInfo(ctx)
	if err != nil {
		t.Fatalf("ServerReflectionInfo: %v", err)
	}
	if err := refStream.Send(&reflectionpb.ServerReflectionRequest{
		MessageRequest: &reflectionpb.ServerReflectionRequest_ListServices{ListServices: ""},
	}); err != nil {
		t.Fatalf("Send reflection request: %v", err)
	}
	refResp, err := refStream.Recv()
	if err != nil {
		t.Fatalf("Recv reflection response: %v", err)
	}
	var names []string
	for _, s := range refResp.GetListServicesResponse().GetService() {
		names = append(names, s.GetName())
	}
	if !slices.Contains(names, "mall.v1.InventoryService") {
		t.Fatalf("expected mall.v1.InventoryService in reflection list, got %v", names)
	}
}
