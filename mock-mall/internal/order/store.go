package order

import (
	"errors"
	"fmt"
	"math"
	"sort"
	"strconv"
	"strings"
	"sync"

	"tako-j/mock-mall/internal/clock"
	"tako-j/mock-mall/internal/jsonfile"
)

const (
	StatusPendingPayment = "PENDING_PAYMENT"
	StatusPaid           = "PAID"
	StatusShipped        = "SHIPPED"
	StatusCompleted      = "COMPLETED"
	StatusCancelled      = "CANCELLED"
)

var (
	ErrOrderNotFound     = errors.New("订单不存在")
	ErrInvalidTransition = errors.New("订单当前状态不允许该操作")
	ErrInvalidAction     = errors.New("未知订单操作")
)

type transitionRule struct {
	from string
	to   string
}

var transitions = map[string]transitionRule{
	"pay":      {from: StatusPendingPayment, to: StatusPaid},
	"ship":     {from: StatusPaid, to: StatusShipped},
	"complete": {from: StatusShipped, to: StatusCompleted},
	"cancel":   {from: StatusPendingPayment, to: StatusCancelled},
}

type Store struct {
	mu     sync.RWMutex
	orders []Order
}

func LoadStore(path string) (*Store, error) {
	items, err := jsonfile.LoadSlice[Order](path)
	if err != nil {
		return nil, err
	}
	for i := range items {
		if items[i].Items == nil {
			items[i].Items = []OrderItem{}
		}
		if items[i].Currency == "" {
			items[i].Currency = "CNY"
		}
	}
	return &Store{orders: items}, nil
}

func round2(v float64) float64 {
	return math.Round(v*100) / 100
}

func (s *Store) List(f Filter) []Order {
	s.mu.RLock()
	defer s.mu.RUnlock()

	out := make([]Order, 0, len(s.orders))
	for _, o := range s.orders {
		if f.UserID != "" && !strings.EqualFold(o.UserID, f.UserID) {
			continue
		}
		if f.Status != "" && !strings.EqualFold(o.Status, f.Status) {
			continue
		}
		if f.SKU != "" && !hasSKU(o, f.SKU) {
			continue
		}
		out = append(out, o)
	}
	sort.Slice(out, func(i, j int) bool {
		if out[i].CreatedAt != out[j].CreatedAt {
			return out[i].CreatedAt > out[j].CreatedAt
		}
		return out[i].OrderID > out[j].OrderID
	})
	return out
}

func hasSKU(o Order, sku string) bool {
	for _, item := range o.Items {
		if strings.EqualFold(item.SKU, sku) {
			return true
		}
	}
	return false
}

func (s *Store) Get(orderID string) (Order, bool) {
	s.mu.RLock()
	defer s.mu.RUnlock()
	for _, o := range s.orders {
		if strings.EqualFold(o.OrderID, orderID) {
			return o, true
		}
	}
	return Order{}, false
}

// Create 由调用方完成字段校验，这里负责计算小计 / 总额、生成订单号并落内存。
func (s *Store) Create(userID string, items []OrderItem, remark string) Order {
	s.mu.Lock()
	defer s.mu.Unlock()

	total := 0.0
	normalized := make([]OrderItem, len(items))
	for i, item := range items {
		item.Subtotal = round2(item.UnitPrice * float64(item.Quantity))
		total += item.Subtotal
		normalized[i] = item
	}
	now := clock.NowString()
	order := Order{
		OrderID:     s.nextOrderIDLocked(),
		UserID:      userID,
		Status:      StatusPendingPayment,
		Items:       normalized,
		TotalAmount: round2(total),
		Currency:    "CNY",
		Remark:      remark,
		CreatedAt:   now,
		UpdatedAt:   now,
	}
	s.orders = append(s.orders, order)
	return order
}

func (s *Store) nextOrderIDLocked() string {
	prefix := "ORD-" + clock.DateStamp() + "-"
	maxSeq := 0
	for _, o := range s.orders {
		if !strings.HasPrefix(o.OrderID, prefix) {
			continue
		}
		n, err := strconv.Atoi(strings.TrimPrefix(o.OrderID, prefix))
		if err == nil && n > maxSeq {
			maxSeq = n
		}
	}
	return fmt.Sprintf("%s%04d", prefix, maxSeq+1)
}

func (s *Store) Transition(orderID, action string) (Order, error) {
	rule, ok := transitions[action]
	if !ok {
		return Order{}, fmt.Errorf("%w: %s", ErrInvalidAction, action)
	}
	s.mu.Lock()
	defer s.mu.Unlock()

	for i := range s.orders {
		if !strings.EqualFold(s.orders[i].OrderID, orderID) {
			continue
		}
		if s.orders[i].Status != rule.from {
			return Order{}, fmt.Errorf("%w: 订单 %s 当前状态 %s，不能执行 %s（需要 %s）",
				ErrInvalidTransition, s.orders[i].OrderID, s.orders[i].Status, action, rule.from)
		}
		s.orders[i].Status = rule.to
		s.orders[i].UpdatedAt = clock.NowString()
		return s.orders[i], nil
	}
	return Order{}, fmt.Errorf("%w: %s", ErrOrderNotFound, orderID)
}
