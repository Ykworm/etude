package product

import (
	"sort"
	"strings"
	"sync"

	"tako-j/mock-mall/internal/jsonfile"
)

type Store struct {
	mu       sync.RWMutex
	products []Product
}

func LoadStore(path string) (*Store, error) {
	items, err := jsonfile.LoadSlice[Product](path)
	if err != nil {
		return nil, err
	}
	for i := range items {
		if items[i].Tags == nil {
			items[i].Tags = []string{}
		}
		if items[i].Attributes == nil {
			items[i].Attributes = map[string]string{}
		}
		if items[i].Currency == "" {
			items[i].Currency = "CNY"
		}
	}
	sort.Slice(items, func(i, j int) bool { return items[i].ProductID < items[j].ProductID })
	return &Store{products: items}, nil
}

func (s *Store) List(f Filter) []Product {
	s.mu.RLock()
	defer s.mu.RUnlock()

	q := strings.ToLower(strings.TrimSpace(f.Query))
	out := make([]Product, 0, len(s.products))
	for _, p := range s.products {
		if f.Category != "" && !strings.EqualFold(p.Category, f.Category) {
			continue
		}
		if f.Status != "" && !strings.EqualFold(p.Status, f.Status) {
			continue
		}
		if q != "" && !matches(p, q) {
			continue
		}
		out = append(out, p)
	}
	return out
}

func matches(p Product, q string) bool {
	for _, field := range []string{p.ProductID, p.SKU, p.Name, p.Brand, p.Description, p.Category} {
		if strings.Contains(strings.ToLower(field), q) {
			return true
		}
	}
	for _, tag := range p.Tags {
		if strings.Contains(strings.ToLower(tag), q) {
			return true
		}
	}
	return false
}

// Get 同时支持按 productId 或 sku 查询，大小写不敏感。
func (s *Store) Get(idOrSKU string) (Product, bool) {
	s.mu.RLock()
	defer s.mu.RUnlock()
	for _, p := range s.products {
		if strings.EqualFold(p.ProductID, idOrSKU) || strings.EqualFold(p.SKU, idOrSKU) {
			return p, true
		}
	}
	return Product{}, false
}

func (s *Store) Categories() []Category {
	s.mu.RLock()
	defer s.mu.RUnlock()

	counts := make(map[string]int)
	for _, p := range s.products {
		counts[p.Category]++
	}
	out := make([]Category, 0, len(counts))
	for name, count := range counts {
		out = append(out, Category{Name: name, ProductCount: count})
	}
	sort.Slice(out, func(i, j int) bool { return out[i].Name < out[j].Name })
	return out
}
