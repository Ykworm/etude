package user

import (
	"fmt"
	"net/http"

	"tako-j/mock-mall/internal/httpx"
)

func NewHandler(store *Store) http.Handler {
	return httpx.NewMux("user", func(mux *http.ServeMux) {
		mux.HandleFunc("GET /api/users", func(w http.ResponseWriter, r *http.Request) {
			q := r.URL.Query()
			items := store.List(Filter{
				Query:       q.Get("q"),
				Department:  q.Get("department"),
				Status:      q.Get("status"),
				MemberLevel: q.Get("memberLevel"),
			})
			httpx.OK(w, httpx.Paginate(r, items))
		})

		mux.HandleFunc("GET /api/users/{userId}", func(w http.ResponseWriter, r *http.Request) {
			id := r.PathValue("userId")
			u, ok := store.Get(id)
			if !ok {
				httpx.NotFound(w, fmt.Sprintf("用户不存在: %s", id))
				return
			}
			httpx.OK(w, u)
		})

		mux.HandleFunc("GET /api/users/{userId}/addresses", func(w http.ResponseWriter, r *http.Request) {
			id := r.PathValue("userId")
			u, ok := store.Get(id)
			if !ok {
				httpx.NotFound(w, fmt.Sprintf("用户不存在: %s", id))
				return
			}
			httpx.OK(w, httpx.Paginate(r, u.Addresses))
		})
	})
}
