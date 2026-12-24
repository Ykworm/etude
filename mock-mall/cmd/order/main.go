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

	"tako-j/mock-mall/internal/order"
	"tako-j/mock-mall/internal/ports"
	"tako-j/mock-mall/internal/server"
)

func main() {
	var dataDir, addr string
	flag.StringVar(&dataDir, "data", "", "数据目录（默认 ./data 或 ./mock-mall/data，也可用 MALL_DATA_DIR）")
	flag.StringVar(&addr, "addr", ports.OrderAddr, "监听地址")
	flag.Parse()

	dir, err := ports.ResolveDataDir(dataDir)
	if err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
	store, err := order.LoadStore(filepath.Join(dir, "orders.json"))
	if err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}

	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	if err := server.Run(ctx, server.Service{Name: "order", Addr: addr, Handler: order.NewHandler(store)}); err != nil {
		slog.Error("order exited", "err", err)
		os.Exit(1)
	}
}
