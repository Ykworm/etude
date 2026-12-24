package main

import (
	"context"
	"flag"
	"fmt"
	"log/slog"
	"os"
	"os/signal"
	"path/filepath"
	"syscall"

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
	flag.StringVar(&dataDir, "data", "", "数据目录（默认 ./data 或 ./mock-mall/data，也可用 MALL_DATA_DIR）")
	flag.StringVar(&host, "host", ports.Host, "监听主机")
	flag.IntVar(&basePort, "base-port", ports.BasePort, "端口基数：IAM=+1、User=+2、Product=+3、Inventory=+4、Order=+5")
	flag.Parse()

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
		{Name: "product", Addr: ports.Addr(host, basePort+3), Handler: product.NewHandler(productStore)},
		{Name: "inventory", Addr: ports.Addr(host, basePort+4), Handler: inventory.NewHandler(inventoryStore)},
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

func exit(err error) {
	fmt.Fprintln(os.Stderr, err)
	os.Exit(1)
}
