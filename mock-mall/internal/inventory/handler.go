package inventory

import (
	"errors"
	"fmt"
	"log/slog"
	"net/http"
	"strconv"
	"strings"

	"tako-j/mock-mall/internal/httpx"
)

type reserveRequest struct {
	SKU         string `json:"sku"`
	Quantity    int    `json:"quantity"`
	WarehouseID string `json:"warehouseId"`
}

type releaseRequest struct {
	ReservationID string `json:"reservationId"`
}

func NewHandler(store *Store) http.Handler {
	return httpx.NewMux("inventory", func(mux *http.ServeMux) {
		mux.HandleFunc("GET /api/inventory", func(w http.ResponseWriter, r *http.Request) {
			q := r.URL.Query()
			lowStockFilter, _ := strconv.ParseBool(q.Get("lowStock"))
			inStockFilter, _ := strconv.ParseBool(q.Get("inStock"))
			items := store.List(Filter{
				SKU:         q.Get("sku"),
				ProductID:   q.Get("productId"),
				WarehouseID: q.Get("warehouseId"),
				LowStock:    lowStockFilter,
				InStock:     inStockFilter,
			})
			httpx.OK(w, httpx.Paginate(r, items))
		})

		mux.HandleFunc("GET /api/inventory/{sku}", func(w http.ResponseWriter, r *http.Request) {
			sku := r.PathValue("sku")
			stock, ok := store.Get(sku)
			if !ok {
				httpx.NotFound(w, fmt.Sprintf("库存记录不存在: %s", sku))
				return
			}
			httpx.OK(w, stock)
		})

		mux.HandleFunc("POST /api/inventory/reserve", func(w http.ResponseWriter, r *http.Request) {
			var req reserveRequest
			if err := httpx.DecodeJSON(r, &req); err != nil {
				httpx.DecodeError(w, err)
				return
			}
			req.SKU = strings.TrimSpace(req.SKU)
			req.WarehouseID = strings.TrimSpace(req.WarehouseID)
			if req.SKU == "" {
				httpx.BadRequest(w, "sku 不能为空")
				return
			}
			if req.Quantity <= 0 {
				httpx.BadRequest(w, "quantity 必须大于 0")
				return
			}
			result, err := store.Reserve(req.SKU, req.Quantity, req.WarehouseID)
			if err != nil {
				writeStoreError(w, err)
				return
			}
			httpx.OK(w, result)
		})

		mux.HandleFunc("POST /api/inventory/release", func(w http.ResponseWriter, r *http.Request) {
			var req releaseRequest
			if err := httpx.DecodeJSON(r, &req); err != nil {
				httpx.DecodeError(w, err)
				return
			}
			req.ReservationID = strings.TrimSpace(req.ReservationID)
			if req.ReservationID == "" {
				httpx.BadRequest(w, "reservationId 不能为空")
				return
			}
			result, err := store.Release(req.ReservationID)
			if err != nil {
				writeStoreError(w, err)
				return
			}
			httpx.OK(w, result)
		})

		mux.HandleFunc("POST /api/inventory/confirm", func(w http.ResponseWriter, r *http.Request) {
			var req releaseRequest
			if err := httpx.DecodeJSON(r, &req); err != nil {
				httpx.DecodeError(w, err)
				return
			}
			req.ReservationID = strings.TrimSpace(req.ReservationID)
			if req.ReservationID == "" {
				httpx.BadRequest(w, "reservationId 不能为空")
				return
			}
			result, err := store.Confirm(req.ReservationID)
			if err != nil {
				writeStoreError(w, err)
				return
			}
			httpx.OK(w, result)
		})
	})
}

func writeStoreError(w http.ResponseWriter, err error) {
	switch {
	case errors.Is(err, ErrSKUNotFound), errors.Is(err, ErrReservationNotFound):
		httpx.NotFound(w, err.Error())
	case errors.Is(err, ErrInsufficientStock), errors.Is(err, ErrInvalidReservation):
		httpx.Conflict(w, err.Error())
	default:
		slog.Error("inventory store error", "err", err)
		httpx.Internal(w, "服务器内部错误")
	}
}
