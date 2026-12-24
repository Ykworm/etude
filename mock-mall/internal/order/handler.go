package order

import (
	"errors"
	"fmt"
	"log/slog"
	"net/http"
	"strings"

	"tako-j/mock-mall/internal/httpx"
)

type createItemRequest struct {
	SKU       string  `json:"sku"`
	ProductID string  `json:"productId"`
	Name      string  `json:"name"`
	Quantity  int     `json:"quantity"`
	UnitPrice float64 `json:"unitPrice"`
}

type createOrderRequest struct {
	UserID string              `json:"userId"`
	Items  []createItemRequest `json:"items"`
	Remark string              `json:"remark"`
}

func NewHandler(store *Store) http.Handler {
	return httpx.NewMux("order", func(mux *http.ServeMux) {
		mux.HandleFunc("GET /api/orders", func(w http.ResponseWriter, r *http.Request) {
			q := r.URL.Query()
			items := store.List(Filter{
				UserID: q.Get("userId"),
				Status: q.Get("status"),
				SKU:    q.Get("sku"),
			})
			httpx.OK(w, httpx.Paginate(r, items))
		})

		mux.HandleFunc("GET /api/orders/{orderId}", func(w http.ResponseWriter, r *http.Request) {
			id := r.PathValue("orderId")
			o, ok := store.Get(id)
			if !ok {
				httpx.NotFound(w, fmt.Sprintf("订单不存在: %s", id))
				return
			}
			httpx.OK(w, o)
		})

		mux.HandleFunc("POST /api/orders", func(w http.ResponseWriter, r *http.Request) {
			var req createOrderRequest
			if err := httpx.DecodeJSON(r, &req); err != nil {
				httpx.DecodeError(w, err)
				return
			}
			req.UserID = strings.TrimSpace(req.UserID)
			req.Remark = strings.TrimSpace(req.Remark)
			if req.UserID == "" {
				httpx.BadRequest(w, "userId 不能为空")
				return
			}
			if len(req.Items) == 0 {
				httpx.BadRequest(w, "items 不能为空")
				return
			}
			items := make([]OrderItem, 0, len(req.Items))
			for i, raw := range req.Items {
				sku := strings.TrimSpace(raw.SKU)
				if sku == "" {
					httpx.BadRequest(w, fmt.Sprintf("items[%d].sku 不能为空", i))
					return
				}
				if raw.Quantity <= 0 {
					httpx.BadRequest(w, fmt.Sprintf("items[%d].quantity 必须大于 0", i))
					return
				}
				if raw.UnitPrice < 0 {
					httpx.BadRequest(w, fmt.Sprintf("items[%d].unitPrice 不能为负数", i))
					return
				}
				items = append(items, OrderItem{
					SKU:       sku,
					ProductID: strings.TrimSpace(raw.ProductID),
					Name:      strings.TrimSpace(raw.Name),
					Quantity:  raw.Quantity,
					UnitPrice: raw.UnitPrice,
				})
			}
			httpx.OK(w, store.Create(req.UserID, items, req.Remark))
		})

		mux.HandleFunc("POST /api/orders/{orderId}/pay", actionHandler(store, "pay"))
		mux.HandleFunc("POST /api/orders/{orderId}/ship", actionHandler(store, "ship"))
		mux.HandleFunc("POST /api/orders/{orderId}/complete", actionHandler(store, "complete"))
		mux.HandleFunc("POST /api/orders/{orderId}/cancel", actionHandler(store, "cancel"))
	})
}

func actionHandler(store *Store, action string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		orderID := r.PathValue("orderId")
		o, err := store.Transition(orderID, action)
		if err != nil {
			switch {
			case errors.Is(err, ErrOrderNotFound):
				httpx.NotFound(w, err.Error())
			case errors.Is(err, ErrInvalidTransition):
				httpx.Conflict(w, err.Error())
			default:
				slog.Error("order transition error", "err", err)
				httpx.Internal(w, "服务器内部错误")
			}
			return
		}
		httpx.OK(w, o)
	}
}
