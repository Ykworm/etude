package iam

import (
	"errors"
	"fmt"
	"log/slog"
	"net/http"
	"strings"

	"tako-j/mock-mall/internal/httpx"
)

type loginRequest struct {
	Username string `json:"username"`
	Password string `json:"password"`
}

type logoutData struct {
	Revoked bool `json:"revoked"`
}

func NewHandler(store *Store) http.Handler {
	return httpx.NewMux("iam", func(mux *http.ServeMux) {
		mux.HandleFunc("POST /api/auth/login", func(w http.ResponseWriter, r *http.Request) {
			var req loginRequest
			if err := httpx.DecodeJSON(r, &req); err != nil {
				httpx.DecodeError(w, err)
				return
			}
			req.Username = strings.TrimSpace(req.Username)
			if req.Username == "" || req.Password == "" {
				httpx.BadRequest(w, "username 和 password 不能为空")
				return
			}
			result, err := store.Authenticate(req.Username, req.Password)
			if err != nil {
				switch {
				case errors.Is(err, ErrAccountNotFound), errors.Is(err, ErrInvalidPassword):
					httpx.Unauthorized(w, "用户名或密码错误")
				case errors.Is(err, ErrAccountDisabled):
					httpx.Forbidden(w, "账号已停用")
				default:
					slog.Error("iam login error", "err", err)
					httpx.Internal(w, "服务器内部错误")
				}
				return
			}
			httpx.OK(w, result)
		})

		mux.HandleFunc("POST /api/auth/logout", func(w http.ResponseWriter, r *http.Request) {
			token := bearerToken(r)
			if token == "" || !store.RevokeToken(token) {
				httpx.Unauthorized(w, "未登录或令牌失效")
				return
			}
			httpx.OK(w, logoutData{Revoked: true})
		})

		mux.HandleFunc("GET /api/auth/me", func(w http.ResponseWriter, r *http.Request) {
			info, ok := store.ValidateToken(bearerToken(r))
			if !ok {
				httpx.Unauthorized(w, "未登录或令牌失效")
				return
			}
			httpx.OK(w, info)
		})

		mux.HandleFunc("GET /api/auth/introspect", func(w http.ResponseWriter, r *http.Request) {
			token := bearerToken(r)
			if token == "" {
				token = r.URL.Query().Get("token")
			}
			info, _ := store.ValidateToken(token)
			httpx.OK(w, info)
		})

		mux.HandleFunc("GET /api/iam/accounts", func(w http.ResponseWriter, r *http.Request) {
			q := r.URL.Query()
			items := store.ListAccounts(AccountFilter{
				Query:    q.Get("q"),
				Status:   q.Get("status"),
				Role:     q.Get("role"),
				TenantID: q.Get("tenantId"),
			})
			httpx.OK(w, httpx.Paginate(r, items))
		})

		mux.HandleFunc("GET /api/iam/accounts/{accountId}", func(w http.ResponseWriter, r *http.Request) {
			id := r.PathValue("accountId")
			detail, ok := store.GetAccount(id)
			if !ok {
				httpx.NotFound(w, fmt.Sprintf("账号不存在: %s", id))
				return
			}
			httpx.OK(w, detail)
		})

		mux.HandleFunc("GET /api/iam/accounts/{accountId}/permissions", func(w http.ResponseWriter, r *http.Request) {
			id := r.PathValue("accountId")
			perms, ok := store.AccountPermissions(id)
			if !ok {
				httpx.NotFound(w, fmt.Sprintf("账号不存在: %s", id))
				return
			}
			httpx.OK(w, perms)
		})

		mux.HandleFunc("GET /api/iam/check", func(w http.ResponseWriter, r *http.Request) {
			q := r.URL.Query()
			accountID := strings.TrimSpace(q.Get("accountId"))
			permission := strings.TrimSpace(q.Get("permission"))
			if accountID == "" || permission == "" {
				httpx.BadRequest(w, "accountId 和 permission 不能为空")
				return
			}
			result, ok := store.Check(accountID, permission)
			if !ok {
				httpx.NotFound(w, fmt.Sprintf("账号不存在: %s", accountID))
				return
			}
			httpx.OK(w, result)
		})

		mux.HandleFunc("GET /api/iam/roles", func(w http.ResponseWriter, r *http.Request) {
			httpx.OK(w, httpx.Paginate(r, store.ListRoles()))
		})

		mux.HandleFunc("GET /api/iam/permissions", func(w http.ResponseWriter, r *http.Request) {
			httpx.OK(w, httpx.Paginate(r, store.ListPermissions()))
		})

		mux.HandleFunc("GET /api/iam/tenants", func(w http.ResponseWriter, r *http.Request) {
			httpx.OK(w, httpx.Paginate(r, store.ListTenants()))
		})
	})
}

func bearerToken(r *http.Request) string {
	header := strings.TrimSpace(r.Header.Get("Authorization"))
	if len(header) > 7 && strings.EqualFold(header[:7], "Bearer ") {
		return strings.TrimSpace(header[7:])
	}
	return ""
}
