package httpx

import (
	"net/http"

	"tako-j/mock-mall/internal/clock"
)

type healthData struct {
	Status  string `json:"status"`
	Service string `json:"service"`
	Time    string `json:"time"`
}

type serviceInfo struct {
	Service string `json:"service"`
	Message string `json:"message"`
	Health  string `json:"health"`
}

// NewMux 创建带 /health、根路径信息和 404 兜底的 mux，并套上公共中间件。
func NewMux(service string, register func(*http.ServeMux)) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /health", func(w http.ResponseWriter, r *http.Request) {
		OK(w, healthData{Status: "ok", Service: service, Time: clock.NowString()})
	})
	mux.HandleFunc("GET /{$}", func(w http.ResponseWriter, r *http.Request) {
		OK(w, serviceInfo{Service: service, Message: "mock mall service", Health: "/health"})
	})
	register(mux)
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		NotFound(w, "接口不存在")
	})
	return WithCommon(service, mux)
}
