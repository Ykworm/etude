package server

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"net/http"
	"time"
)

type Service struct {
	Name    string
	Addr    string
	Handler http.Handler
}

// Run 同时启动一组 HTTP 服务；任一服务异常退出或 ctx 取消时统一优雅关闭。
func Run(ctx context.Context, services ...Service) error {
	if len(services) == 0 {
		return errors.New("没有可启动的服务")
	}
	ctx, cancel := context.WithCancel(ctx)
	defer cancel()

	servers := make([]*http.Server, 0, len(services))
	errCh := make(chan error, len(services))

	for _, svc := range services {
		srv := &http.Server{
			Addr:              svc.Addr,
			Handler:           svc.Handler,
			ReadHeaderTimeout: 5 * time.Second,
			ReadTimeout:       15 * time.Second,
			WriteTimeout:      15 * time.Second,
			IdleTimeout:       60 * time.Second,
		}
		servers = append(servers, srv)
		slog.Info("service listening", "service", svc.Name, "addr", svc.Addr)
		go func(name string, s *http.Server) {
			err := s.ListenAndServe()
			if err != nil && !errors.Is(err, http.ErrServerClosed) {
				errCh <- fmt.Errorf("%s 服务启动或运行失败: %w", name, err)
				return
			}
			errCh <- nil
		}(svc.Name, srv)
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

	shutdownCtx, stop := context.WithTimeout(context.Background(), 5*time.Second)
	defer stop()
	for _, srv := range servers {
		_ = srv.Shutdown(shutdownCtx)
	}
	return firstErr
}
