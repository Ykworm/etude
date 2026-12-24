package grpcx

import (
	"context"
	"crypto/rand"
	"encoding/hex"
	"fmt"
	"log/slog"
	"runtime/debug"
	"time"

	"google.golang.org/grpc"
	"google.golang.org/grpc/codes"
	"google.golang.org/grpc/health"
	healthpb "google.golang.org/grpc/health/grpc_health_v1"
	"google.golang.org/grpc/metadata"
	"google.golang.org/grpc/reflection"
	"google.golang.org/grpc/status"

	mallv1 "tako-j/mock-mall/gen/mall/v1"
)

func newRequestID() string {
	var b [8]byte
	if _, err := rand.Read(b[:]); err != nil {
		return fmt.Sprintf("%x", time.Now().UnixNano())
	}
	return hex.EncodeToString(b[:])
}

// NewServer 创建带日志/panic 恢复拦截器、标准健康检查与 Server Reflection 的 gRPC 服务。
// 开启 reflection 是为了支持 MCP Gateway（如 IBM ContextForge）和 grpcurl 自动发现服务与方法定义。
func NewServer(serviceName string, grpcServiceNames ...string) *grpc.Server {
	s := grpc.NewServer(grpc.UnaryInterceptor(unaryInterceptor(serviceName)))

	hs := health.NewServer()
	hs.SetServingStatus("", healthpb.HealthCheckResponse_SERVING)
	hs.SetServingStatus(serviceName, healthpb.HealthCheckResponse_SERVING)
	for _, fullName := range grpcServiceNames {
		if fullName != "" {
			hs.SetServingStatus(fullName, healthpb.HealthCheckResponse_SERVING)
		}
	}
	healthpb.RegisterHealthServer(s, hs)
	reflection.Register(s)
	return s
}

func unaryInterceptor(service string) grpc.UnaryServerInterceptor {
	return func(ctx context.Context, req any, info *grpc.UnaryServerInfo, handler grpc.UnaryHandler) (resp any, err error) {
		reqID := newRequestID()
		_ = grpc.SetHeader(ctx, metadata.Pairs("x-request-id", reqID))
		start := time.Now()

		defer func() {
			if p := recover(); p != nil {
				slog.Error("grpc handler panic",
					"service", service,
					"method", info.FullMethod,
					"panic", fmt.Sprint(p),
					"stack", string(debug.Stack()),
					"request_id", reqID,
				)
				err = status.Error(codes.Internal, "服务器内部错误")
			}
			slog.Info("grpc request",
				"service", service,
				"method", info.FullMethod,
				"code", status.Code(err).String(),
				"duration_ms", time.Since(start).Milliseconds(),
				"request_id", reqID,
			)
		}()

		return handler(ctx, req)
	}
}

// Paginate 与 HTTP 侧保持一致的分页规则：page 默认 1，pageSize 默认 20、最大 100。
func Paginate[T any](items []T, page, pageSize int32) ([]T, *mallv1.PageInfo) {
	if page < 1 {
		page = 1
	}
	if pageSize < 1 {
		pageSize = 20
	}
	if pageSize > 100 {
		pageSize = 100
	}

	total := int32(len(items))
	start := (page - 1) * pageSize
	if start > total {
		start = total
	}
	end := start + pageSize
	if end > total {
		end = total
	}

	out := make([]T, 0, end-start)
	out = append(out, items[start:end]...)
	return out, &mallv1.PageInfo{
		Page:     page,
		PageSize: pageSize,
		Total:    total,
	}
}
