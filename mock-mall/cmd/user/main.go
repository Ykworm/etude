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

	"tako-j/mock-mall/internal/ports"
	"tako-j/mock-mall/internal/server"
	"tako-j/mock-mall/internal/user"
)

func main() {
	var dataDir, addr string
	flag.StringVar(&dataDir, "data", "", "数据目录（默认 ./data 或 ./mock-mall/data，也可用 MALL_DATA_DIR）")
	flag.StringVar(&addr, "addr", ports.UserAddr, "监听地址")
	flag.Parse()

	dir, err := ports.ResolveDataDir(dataDir)
	if err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
	store, err := user.LoadStore(filepath.Join(dir, "users.json"))
	if err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}

	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	if err := server.Run(ctx, server.Service{Name: "user", Addr: addr, Handler: user.NewHandler(store)}); err != nil {
		slog.Error("user exited", "err", err)
		os.Exit(1)
	}
}
