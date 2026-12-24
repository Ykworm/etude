package main

import (
	"context"
	"flag"
	"fmt"
	"log/slog"
	"net/http"
	"os"
	"os/signal"
	"path/filepath"
	"syscall"
	"time"

	"google.golang.org/grpc"
	"google.golang.org/grpc/credentials/insecure"
	healthpb "google.golang.org/grpc/health/grpc_health_v1"

	"tako-j/mock-mall/internal/iam"
	"tako-j/mock-mall/internal/inventory"
	"tako-j/mock-mall/internal/order"
	"tako-j/mock-mall/internal/ports"
	"tako-j/mock-mall/internal/product"
	"tako-j/mock-mall/internal/server"
	"tako-j/mock-mall/internal/user"
)

func main() {
	var dataDir, host string
	var basePort int
	var healthcheck bool
	flag.StringVar(&dataDir, "data", "", "数据目录（默认 ./data 或 ./mock-mall/data，也可用 MALL_DATA_DIR）")
	flag.StringVar(&host, "host", ports.Host, "监听主机")
	flag.IntVar(&basePort, "base-port", ports.BasePort, "端口基数：IAM(HTTP)=+1、User(HTTP)=+2、Product(gRPC)=+3、Inventory(gRPC)=+4、Order(HTTP)=+5")
	flag.BoolVar(&healthcheck, "healthcheck", false, "检查全部 5 个服务（HTTP /health + gRPC Health）是否就绪并立即退出")
	flag.Parse()

	if healthcheck {
		if err := checkAllHealthy(checkHost(host), basePort); err != nil {
			exit(err)
		}
		return
	}

	dir, err := ports.ResolveDataDir(dataDir)
	if err != nil {
		exit(err)
	}

	iamStore, err := iam.LoadStore(filepath.Join(dir, "iam.json"))
	if err != nil {
		exit(err)
	}
	userStore, err := user.LoadStore(filepath.Join(dir, "users.json"))
	if err != nil {
		exit(err)
	}
	productStore, err := product.LoadStore(filepath.Join(dir, "products.json"))
	if err != nil {
		exit(err)
	}
	inventoryStore, err := inventory.LoadStore(filepath.Join(dir, "inventory.json"))
	if err != nil {
		exit(err)
	}
	orderStore, err := order.LoadStore(filepath.Join(dir, "orders.json"))
	if err != nil {
		exit(err)
	}

	services := []server.Service{
		{Name: "iam", Addr: ports.Addr(host, basePort+1), Handler: iam.NewHandler(iamStore)},
		{Name: "user", Addr: ports.Addr(host, basePort+2), Handler: user.NewHandler(userStore)},
		{Name: "product", Addr: ports.Addr(host, basePort+3), GRPC: product.NewGRPCServer(productStore)},
		{Name: "inventory", Addr: ports.Addr(host, basePort+4), GRPC: inventory.NewGRPCServer(inventoryStore)},
		{Name: "order", Addr: ports.Addr(host, basePort+5), Handler: order.NewHandler(orderStore)},
	}

	slog.Info("mock mall starting", "data_dir", dir, "base_port", basePort)
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	if err := server.Run(ctx, services...); err != nil {
		slog.Error("mock mall exited", "err", err)
		os.Exit(1)
	}
}

func checkHost(host string) string {
	switch host {
	case "", "0.0.0.0", "::", "localhost":
		return ports.Host
	default:
		return host
	}
}

func checkAllHealthy(host string, basePort int) error {
	httpPorts := []struct {
		name string
		port int
	}{
		{"iam", basePort + 1},
		{"user", basePort + 2},
		{"order", basePort + 5},
	}
	client := &http.Client{Timeout: time.Second}
	for _, svc := range httpPorts {
		url := fmt.Sprintf("http://%s/health", ports.Addr(host, svc.port))
		resp, err := client.Get(url)
		if err != nil {
			return fmt.Errorf("%s HTTP 健康检查失败: %w", svc.name, err)
		}
		_ = resp.Body.Close()
		if resp.StatusCode != http.StatusOK {
			return fmt.Errorf("%s HTTP 健康检查返回 %d", svc.name, resp.StatusCode)
		}
	}

	grpcPorts := []struct {
		name string
		port int
	}{
		{"product", basePort + 3},
		{"inventory", basePort + 4},
	}
	for _, svc := range grpcPorts {
		addr := ports.Addr(host, svc.port)
		if err := checkGRPCHealth(addr, svc.name); err != nil {
			return fmt.Errorf("%s gRPC 健康检查失败: %w", svc.name, err)
		}
	}
	return nil
}

func checkGRPCHealth(addr, serviceName string) error {
	conn, err := grpc.NewClient(addr, grpc.WithTransportCredentials(insecure.NewCredentials()))
	if err != nil {
		return err
	}
	defer func() { _ = conn.Close() }()

	ctx, cancel := context.WithTimeout(context.Background(), time.Second)
	defer cancel()
	resp, err := healthpb.NewHealthClient(conn).Check(ctx, &healthpb.HealthCheckRequest{Service: serviceName})
	if err != nil {
		return err
	}
	if resp.GetStatus() != healthpb.HealthCheckResponse_SERVING {
		return fmt.Errorf("status=%s", resp.GetStatus().String())
	}
	return nil
}

func exit(err error) {
	fmt.Fprintln(os.Stderr, err)
	os.Exit(1)
}
