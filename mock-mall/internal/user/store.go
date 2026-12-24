package user

import (
	"sort"
	"strings"
	"sync"

	"tako-j/mock-mall/internal/jsonfile"
)

type Store struct {
	mu    sync.RWMutex
	users []User
}

func LoadStore(path string) (*Store, error) {
	items, err := jsonfile.LoadSlice[User](path)
	if err != nil {
		return nil, err
	}
	for i := range items {
		if items[i].Addresses == nil {
			items[i].Addresses = []Address{}
		}
	}
	sort.Slice(items, func(i, j int) bool { return items[i].UserID < items[j].UserID })
	return &Store{users: items}, nil
}

func (s *Store) List(f Filter) []User {
	s.mu.RLock()
	defer s.mu.RUnlock()

	q := strings.ToLower(strings.TrimSpace(f.Query))
	out := make([]User, 0, len(s.users))
	for _, u := range s.users {
		if f.Department != "" && !strings.EqualFold(u.Department, f.Department) {
			continue
		}
		if f.Status != "" && !strings.EqualFold(u.Status, f.Status) {
			continue
		}
		if f.MemberLevel != "" && !strings.EqualFold(u.MemberLevel, f.MemberLevel) {
			continue
		}
		if q != "" && !matches(u, q) {
			continue
		}
		out = append(out, u)
	}
	return out
}

func matches(u User, q string) bool {
	for _, field := range []string{u.UserID, u.Username, u.Name, u.Email, u.Phone, u.Department} {
		if strings.Contains(strings.ToLower(field), q) {
			return true
		}
	}
	return false
}

// Get 同时支持按 userId 或 username 查询，大小写不敏感。
func (s *Store) Get(idOrUsername string) (User, bool) {
	s.mu.RLock()
	defer s.mu.RUnlock()
	for _, u := range s.users {
		if strings.EqualFold(u.UserID, idOrUsername) || strings.EqualFold(u.Username, idOrUsername) {
			return u, true
		}
	}
	return User{}, false
}
