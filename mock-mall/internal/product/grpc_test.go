package product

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

func startTestGRPC(t *testing.T) (*grpc.ClientConn, mallv1.ProductServiceClient) {
	t.Helper()
	store, err := LoadStore(filepath.Join("..", "..", "data", "products.json"))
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
	return conn, mallv1.NewProductServiceClient(conn)
}

func TestProductGRPC(t *testing.T) {
	conn, client := startTestGRPC(t)
	ctx := context.Background()

	// 1. 关键词搜索
	listResp, err := client.ListProducts(ctx, &mallv1.ListProductsRequest{Query: "耳机"})
	if err != nil {
		t.Fatalf("ListProducts: %v", err)
	}
	if listResp.GetPage().GetTotal() != 1 || len(listResp.GetItems()) != 1 {
		t.Fatalf("expected 1 product, got total=%d len=%d", listResp.GetPage().GetTotal(), len(listResp.GetItems()))
	}
	if listResp.GetItems()[0].GetProductId() != "P-1001" {
		t.Fatalf("unexpected product: %+v", listResp.GetItems()[0])
	}

	// 2. 按 SKU 查询详情
	prod, err := client.GetProduct(ctx, &mallv1.GetProductRequest{ProductId: "sku-1003"})
	if err != nil {
		t.Fatalf("GetProduct: %v", err)
	}
	if prod.GetProductId() != "P-1003" || prod.GetPrice() != 359 {
		t.Fatalf("unexpected product detail: %+v", prod)
	}

	// 3. 参数校验与 NotFound
	if _, err := client.GetProduct(ctx, &mallv1.GetProductRequest{}); status.Code(err) != codes.InvalidArgument {
		t.Fatalf("expected InvalidArgument, got %v", err)
	}
	if _, err := client.GetProduct(ctx, &mallv1.GetProductRequest{ProductId: "P-9999"}); status.Code(err) != codes.NotFound {
		t.Fatalf("expected NotFound, got %v", err)
	}

	// 4. 分类列表分页
	cats, err := client.ListCategories(ctx, &mallv1.ListCategoriesRequest{Page: 1, PageSize: 2})
	if err != nil {
		t.Fatalf("ListCategories: %v", err)
	}
	if len(cats.GetItems()) != 2 || cats.GetPage().GetTotal() < 3 {
		t.Fatalf("unexpected categories page: len=%d page=%+v", len(cats.GetItems()), cats.GetPage())
	}

	// 5. Health 检查
	hc, err := healthpb.NewHealthClient(conn).Check(ctx, &healthpb.HealthCheckRequest{Service: "product"})
	if err != nil || hc.GetStatus() != healthpb.HealthCheckResponse_SERVING {
		t.Fatalf("health check failed: resp=%v err=%v", hc, err)
	}

	// 6. Server Reflection 检查（供 MCP Gateway 自动发现）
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
	if !slices.Contains(names, "mall.v1.ProductService") {
		t.Fatalf("expected mall.v1.ProductService in reflection list, got %v", names)
	}
}
