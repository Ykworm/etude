package inventory

import (
	"context"
	"errors"
	"log/slog"
	"strings"

	"google.golang.org/grpc"
	"google.golang.org/grpc/codes"
	"google.golang.org/grpc/status"

	mallv1 "tako-j/mock-mall/gen/mall/v1"
	"tako-j/mock-mall/internal/grpcx"
)

type grpcServer struct {
	mallv1.UnimplementedInventoryServiceServer
	store *Store
}

// RegisterGRPC 将 InventoryService 注册到指定的 gRPC Server。
func RegisterGRPC(s *grpc.Server, store *Store) {
	mallv1.RegisterInventoryServiceServer(s, &grpcServer{store: store})
}

// NewGRPCServer 创建并注册好 InventoryService、健康检查和 Server Reflection 的 gRPC Server。
func NewGRPCServer(store *Store) *grpc.Server {
	s := grpcx.NewServer("inventory", mallv1.InventoryService_ServiceDesc.ServiceName)
	RegisterGRPC(s, store)
	return s
}

func (g *grpcServer) ListInventory(_ context.Context, req *mallv1.ListInventoryRequest) (*mallv1.ListInventoryResponse, error) {
	items := g.store.List(Filter{
		SKU:         req.GetSku(),
		ProductID:   req.GetProductId(),
		WarehouseID: req.GetWarehouseId(),
		LowStock:    req.GetLowStock(),
		InStock:     req.GetInStock(),
	})
	paged, pageInfo := grpcx.Paginate(items, req.GetPage(), req.GetPageSize())

	pbItems := make([]*mallv1.StockView, 0, len(paged))
	for _, st := range paged {
		pbItems = append(pbItems, toPBStockView(st))
	}
	return &mallv1.ListInventoryResponse{
		Items: pbItems,
		Page:  pageInfo,
	}, nil
}

func (g *grpcServer) GetSKUStock(_ context.Context, req *mallv1.GetSKUStockRequest) (*mallv1.SKUStock, error) {
	sku := strings.TrimSpace(req.GetSku())
	if sku == "" {
		return nil, status.Error(codes.InvalidArgument, "sku 不能为空")
	}
	stock, ok := g.store.Get(sku)
	if !ok {
		return nil, status.Errorf(codes.NotFound, "库存记录不存在: %s", sku)
	}
	warehouses := make([]*mallv1.StockView, 0, len(stock.Warehouses))
	for _, wh := range stock.Warehouses {
		warehouses = append(warehouses, toPBStockView(wh))
	}
	return &mallv1.SKUStock{
		Sku:            stock.SKU,
		ProductId:      stock.ProductID,
		TotalAvailable: int32(stock.TotalAvailable),
		TotalReserved:  int32(stock.TotalReserved),
		Warehouses:     warehouses,
	}, nil
}

func (g *grpcServer) ReserveInventory(_ context.Context, req *mallv1.ReserveInventoryRequest) (*mallv1.ReservationView, error) {
	sku := strings.TrimSpace(req.GetSku())
	warehouseID := strings.TrimSpace(req.GetWarehouseId())
	if sku == "" {
		return nil, status.Error(codes.InvalidArgument, "sku 不能为空")
	}
	if req.GetQuantity() <= 0 {
		return nil, status.Error(codes.InvalidArgument, "quantity 必须大于 0")
	}
	res, err := g.store.Reserve(sku, int(req.GetQuantity()), warehouseID)
	if err != nil {
		return nil, toGRPCError(err)
	}
	return toPBReservationView(res), nil
}

func (g *grpcServer) ReleaseReservation(_ context.Context, req *mallv1.ReleaseReservationRequest) (*mallv1.ReservationView, error) {
	id := strings.TrimSpace(req.GetReservationId())
	if id == "" {
		return nil, status.Error(codes.InvalidArgument, "reservation_id 不能为空")
	}
	res, err := g.store.Release(id)
	if err != nil {
		return nil, toGRPCError(err)
	}
	return toPBReservationView(res), nil
}

func (g *grpcServer) ConfirmReservation(_ context.Context, req *mallv1.ConfirmReservationRequest) (*mallv1.ReservationView, error) {
	id := strings.TrimSpace(req.GetReservationId())
	if id == "" {
		return nil, status.Error(codes.InvalidArgument, "reservation_id 不能为空")
	}
	res, err := g.store.Confirm(id)
	if err != nil {
		return nil, toGRPCError(err)
	}
	return toPBReservationView(res), nil
}

func toPBStockView(st StockView) *mallv1.StockView {
	return &mallv1.StockView{
		Sku:           st.SKU,
		ProductId:     st.ProductID,
		WarehouseId:   st.WarehouseID,
		WarehouseName: st.WarehouseName,
		Available:     int32(st.Available),
		Reserved:      int32(st.Reserved),
		SafetyStock:   int32(st.SafetyStock),
		UpdatedAt:     st.UpdatedAt,
		LowStock:      st.LowStock,
	}
}

func toPBReservationView(res ReservationView) *mallv1.ReservationView {
	return &mallv1.ReservationView{
		ReservationId:      res.ReservationID,
		Sku:                res.SKU,
		ProductId:          res.ProductID,
		WarehouseId:        res.WarehouseID,
		WarehouseName:      res.WarehouseName,
		Quantity:           int32(res.Quantity),
		Status:             res.Status,
		CreatedAt:          res.CreatedAt,
		UpdatedAt:          res.UpdatedAt,
		RemainingAvailable: int32(res.RemainingAvailable),
	}
}

func toGRPCError(err error) error {
	switch {
	case errors.Is(err, ErrSKUNotFound), errors.Is(err, ErrReservationNotFound):
		return status.Error(codes.NotFound, err.Error())
	case errors.Is(err, ErrInsufficientStock), errors.Is(err, ErrInvalidReservation):
		return status.Error(codes.FailedPrecondition, err.Error())
	default:
		slog.Error("inventory store error", "err", err)
		return status.Error(codes.Internal, "服务器内部错误")
	}
}
