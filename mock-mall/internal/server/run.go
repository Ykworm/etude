package server

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"net"
	"net/http"
	"time"

	"google.golang.org/grpc"
)

type Service struct {
	Name    string
	Addr    string
	Handler http.Handler
	GRPC    *grpc.Server
}

// Run 同时启动一组 HTTP / gRPC 服务；任一服务异常退出或 ctx 取消时统一优雅关闭。
func Run(ctx context.Context, services ...Service) error {
	if len(services) == 0 {
		return errors.New("没有可启动的服务")
	}
	ctx, cancel := context.WithCancel(ctx)
	defer cancel()

	httpServers := make([]*http.Server, 0, len(services))
	grpcServers := make([]*grpc.Server, 0, len(services))
	errCh := make(chan error, len(services))

	for _, svc := range services {
		switch {
		case svc.GRPC != nil:
			lis, err := net.Listen("tcp", svc.Addr)
			if err != nil {
				cancel()
				shutdownAll(httpServers, grpcServers)
				return fmt.Errorf("%s gRPC 监听失败 (%s): %w", svc.Name, svc.Addr, err)
			}
			grpcServers = append(grpcServers, svc.GRPC)
			slog.Info("service listening", "service", svc.Name, "protocol", "grpc", "addr", svc.Addr)
			go func(name string, s *grpc.Server, l net.Listener) {
				err := s.Serve(l)
				if err != nil && !errors.Is(err, grpc.ErrServerStopped) {
					errCh <- fmt.Errorf("%s gRPC 服务运行失败: %w", name, err)
					return
				}
				errCh <- nil
			}(svc.Name, svc.GRPC, lis)

		case svc.Handler != nil:
			srv := &http.Server{
				Addr:              svc.Addr,
				Handler:           svc.Handler,
				ReadHeaderTimeout: 5 * time.Second,
				ReadTimeout:       15 * time.Second,
				WriteTimeout:      15 * time.Second,
				IdleTimeout:       60 * time.Second,
			}
			httpServers = append(httpServers, srv)
			slog.Info("service listening", "service", svc.Name, "protocol", "http", "addr", svc.Addr)
			go func(name string, s *http.Server) {
				err := s.ListenAndServe()
				if err != nil && !errors.Is(err, http.ErrServerClosed) {
					errCh <- fmt.Errorf("%s HTTP 服务启动或运行失败: %w", name, err)
					return
				}
				errCh <- nil
			}(svc.Name, srv)

		default:
			cancel()
			shutdownAll(httpServers, grpcServers)
			return fmt.Errorf("%s 服务未提供 Handler 或 GRPC Server", svc.Name)
		}
	}

	var firstErr error
	select {
	case <-ctx.Done():
	case err := <-errCh:
		if err != nil {
			firstErr = err
		}
		cancel()
	}

	shutdownAll(httpServers, grpcServers)
	return firstErr
}

func shutdownAll(httpServers []*http.Server, grpcServers []*grpc.Server) {
	shutdownCtx, stop := context.WithTimeout(context.Background(), 5*time.Second)
	defer stop()
	for _, srv := range httpServers {
		_ = srv.Shutdown(shutdownCtx)
	}
	for _, gs := range grpcServers {
		done := make(chan struct{})
		go func(s *grpc.Server) {
			s.GracefulStop()
			close(done)
		}(gs)
		select {
		case <-done:
		case <-shutdownCtx.Done():
			gs.Stop()
		}
	}
}
