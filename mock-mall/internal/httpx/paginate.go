package httpx

import (
	"net/http"
	"strconv"
)

type Page struct {
	Page     int `json:"page"`
	PageSize int `json:"pageSize"`
	Total    int `json:"total"`
}

type ListData[T any] struct {
	Items []T  `json:"items"`
	Page  Page `json:"page"`
}

func parseIntDefault(raw string, fallback int) int {
	if raw == "" {
		return fallback
	}
	n, err := strconv.Atoi(raw)
	if err != nil {
		return fallback
	}
	return n
}

func ParsePagination(r *http.Request) (page, pageSize int) {
	q := r.URL.Query()
	page = parseIntDefault(q.Get("page"), 1)
	if page < 1 {
		page = 1
	}
	pageSize = parseIntDefault(q.Get("pageSize"), 20)
	if pageSize < 1 {
		pageSize = 20
	}
	if pageSize > 100 {
		pageSize = 100
	}
	return page, pageSize
}

// Paginate 按 page / pageSize 切页，空结果也返回 [] 而不是 null。
func Paginate[T any](r *http.Request, items []T) ListData[T] {
	page, pageSize := ParsePagination(r)
	total := len(items)
	start := (page - 1) * pageSize
	if start > total {
		start = total
	}
	end := start + pageSize
	if end > total {
		end = total
	}
	pageItems := make([]T, 0, end-start)
	pageItems = append(pageItems, items[start:end]...)
	return ListData[T]{
		Items: pageItems,
		Page:  Page{Page: page, PageSize: pageSize, Total: total},
	}
}
