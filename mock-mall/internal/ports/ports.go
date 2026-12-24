package ports

import (
	"fmt"
	"net"
	"os"
	"path/filepath"
	"strconv"
	"strings"
)

const (
	Host     = "127.0.0.1"
	BasePort = 18100

	IAMPort       = BasePort + 1
	UserPort      = BasePort + 2
	ProductPort   = BasePort + 3
	InventoryPort = BasePort + 4
	OrderPort     = BasePort + 5

	IAMAddr       = "127.0.0.1:18101"
	UserAddr      = "127.0.0.1:18102"
	ProductAddr   = "127.0.0.1:18103"
	InventoryAddr = "127.0.0.1:18104"
	OrderAddr     = "127.0.0.1:18105"
)

func Addr(host string, port int) string {
	return net.JoinHostPort(host, strconv.Itoa(port))
}

// ResolveDataDir 按显式参数、环境变量、当前目录、仓库根目录下的 mock-mall/data 依次查找数据目录。
func ResolveDataDir(explicit string) (string, error) {
	if explicit != "" {
		return absDir(explicit)
	}
	if env := os.Getenv("MALL_DATA_DIR"); env != "" {
		return absDir(env)
	}
	candidates := []string{"data", filepath.Join("mock-mall", "data")}
	for _, candidate := range candidates {
		if info, err := os.Stat(candidate); err == nil && info.IsDir() {
			return filepath.Abs(candidate)
		}
	}
	return "", fmt.Errorf("未找到数据目录，请用 -data 指定（已尝试：%s）", strings.Join(candidates, "、"))
}

func absDir(dir string) (string, error) {
	info, err := os.Stat(dir)
	if err != nil {
		return "", fmt.Errorf("数据目录不可用: %w", err)
	}
	if !info.IsDir() {
		return "", fmt.Errorf("数据路径不是目录: %s", dir)
	}
	return filepath.Abs(dir)
}
