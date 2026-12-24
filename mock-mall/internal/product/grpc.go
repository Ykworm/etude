package product

import (
	"context"
	"strings"

	"google.golang.org/grpc"
	"google.golang.org/grpc/codes"
	"google.golang.org/grpc/status"

	mallv1 "tako-j/mock-mall/gen/mall/v1"
	"tako-j/mock-mall/internal/grpcx"
)

type grpcServer struct {
	mallv1.UnimplementedProductServiceServer
	store *Store
}

// RegisterGRPC 将 ProductService 注册到指定的 gRPC Server。
func RegisterGRPC(s *grpc.Server, store *Store) {
	mallv1.RegisterProductServiceServer(s, &grpcServer{store: store})
}

// NewGRPCServer 创建并注册好 ProductService、健康检查和 Server Reflection 的 gRPC Server。
func NewGRPCServer(store *Store) *grpc.Server {
	s := grpcx.NewServer("product", mallv1.ProductService_ServiceDesc.ServiceName)
	RegisterGRPC(s, store)
	return s
}

func (g *grpcServer) ListProducts(_ context.Context, req *mallv1.ListProductsRequest) (*mallv1.ListProductsResponse, error) {
	items := g.store.List(Filter{
		Query:    req.GetQuery(),
		Category: req.GetCategory(),
		Status:   req.GetStatus(),
	})
	paged, pageInfo := grpcx.Paginate(items, req.GetPage(), req.GetPageSize())

	pbItems := make([]*mallv1.Product, 0, len(paged))
	for _, p := range paged {
		pbItems = append(pbItems, toPBProduct(p))
	}
	return &mallv1.ListProductsResponse{
		Items: pbItems,
		Page:  pageInfo,
	}, nil
}

func (g *grpcServer) GetProduct(_ context.Context, req *mallv1.GetProductRequest) (*mallv1.Product, error) {
	id := strings.TrimSpace(req.GetProductId())
	if id == "" {
		return nil, status.Error(codes.InvalidArgument, "product_id 不能为空")
	}
	p, ok := g.store.Get(id)
	if !ok {
		return nil, status.Errorf(codes.NotFound, "商品不存在: %s", id)
	}
	return toPBProduct(p), nil
}

func (g *grpcServer) ListCategories(_ context.Context, req *mallv1.ListCategoriesRequest) (*mallv1.ListCategoriesResponse, error) {
	paged, pageInfo := grpcx.Paginate(g.store.Categories(), req.GetPage(), req.GetPageSize())
	pbItems := make([]*mallv1.Category, 0, len(paged))
	for _, c := range paged {
		pbItems = append(pbItems, &mallv1.Category{
			Name:         c.Name,
			ProductCount: int32(c.ProductCount),
		})
	}
	return &mallv1.ListCategoriesResponse{
		Items: pbItems,
		Page:  pageInfo,
	}, nil
}

func toPBProduct(p Product) *mallv1.Product {
	tags := make([]string, len(p.Tags))
	copy(tags, p.Tags)

	attrs := make(map[string]string, len(p.Attributes))
	for k, v := range p.Attributes {
		attrs[k] = v
	}

	return &mallv1.Product{
		ProductId:   p.ProductID,
		Sku:         p.SKU,
		Name:        p.Name,
		Category:    p.Category,
		Brand:       p.Brand,
		Description: p.Description,
		Price:       p.Price,
		Currency:    p.Currency,
		Status:      p.Status,
		Tags:        tags,
		Attributes:  attrs,
		CreatedAt:   p.CreatedAt,
		UpdatedAt:   p.UpdatedAt,
	}
}
