package product

import (
	"fmt"
	"net/http"

	"tako-j/mock-mall/internal/httpx"
)

func NewHandler(store *Store) http.Handler {
	return httpx.NewMux("product", func(mux *http.ServeMux) {
		mux.HandleFunc("GET /api/products", func(w http.ResponseWriter, r *http.Request) {
			q := r.URL.Query()
			items := store.List(Filter{
				Query:    q.Get("q"),
				Category: q.Get("category"),
				Status:   q.Get("status"),
			})
			httpx.OK(w, httpx.Paginate(r, items))
		})

		mux.HandleFunc("GET /api/products/{productId}", func(w http.ResponseWriter, r *http.Request) {
			id := r.PathValue("productId")
			p, ok := store.Get(id)
			if !ok {
				httpx.NotFound(w, fmt.Sprintf("商品不存在: %s", id))
				return
			}
			httpx.OK(w, p)
		})

		mux.HandleFunc("GET /api/categories", func(w http.ResponseWriter, r *http.Request) {
			httpx.OK(w, httpx.Paginate(r, store.Categories()))
		})
	})
}
