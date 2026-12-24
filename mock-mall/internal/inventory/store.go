package inventory

import (
	"errors"
	"fmt"
	"sort"
	"strings"
	"sync"

	"tako-j/mock-mall/internal/clock"
	"tako-j/mock-mall/internal/jsonfile"
)

const (
	ReservationReserved  = "RESERVED"
	ReservationReleased  = "RELEASED"
	ReservationConfirmed = "CONFIRMED"
)

var (
	ErrSKUNotFound         = errors.New("库存记录不存在")
	ErrInsufficientStock   = errors.New("可用库存不足")
	ErrReservationNotFound = errors.New("预约单不存在")
	ErrInvalidReservation  = errors.New("预约单状态不允许该操作")
)

type Store struct {
	mu           sync.RWMutex
	stocks       []Stock
	reservations map[string]*Reservation
	seq          int
}

func LoadStore(path string) (*Store, error) {
	items, err := jsonfile.LoadSlice[Stock](path)
	if err != nil {
		return nil, err
	}
	sort.Slice(items, func(i, j int) bool {
		if items[i].SKU != items[j].SKU {
			return items[i].SKU < items[j].SKU
		}
		return items[i].WarehouseID < items[j].WarehouseID
	})
	return &Store{
		stocks:       items,
		reservations: make(map[string]*Reservation),
	}, nil
}

func lowStock(s Stock) bool {
	return s.Available <= s.SafetyStock
}

func view(s Stock) StockView {
	return StockView{Stock: s, LowStock: lowStock(s)}
}

func (s *Store) List(f Filter) []StockView {
	s.mu.RLock()
	defer s.mu.RUnlock()

	out := make([]StockView, 0, len(s.stocks))
	for _, st := range s.stocks {
		if f.SKU != "" && !strings.EqualFold(st.SKU, f.SKU) {
			continue
		}
		if f.ProductID != "" && !strings.EqualFold(st.ProductID, f.ProductID) {
			continue
		}
		if f.WarehouseID != "" && !strings.EqualFold(st.WarehouseID, f.WarehouseID) {
			continue
		}
		if f.LowStock && !lowStock(st) {
			continue
		}
		if f.InStock && st.Available <= 0 {
			continue
		}
		out = append(out, view(st))
	}
	return out
}

func (s *Store) Get(sku string) (SKUStock, bool) {
	s.mu.RLock()
	defer s.mu.RUnlock()

	var result SKUStock
	found := false
	for _, st := range s.stocks {
		if !strings.EqualFold(st.SKU, sku) {
			continue
		}
		found = true
		if result.SKU == "" {
			result.SKU = st.SKU
			result.ProductID = st.ProductID
		}
		result.TotalAvailable += st.Available
		result.TotalReserved += st.Reserved
		result.Warehouses = append(result.Warehouses, view(st))
	}
	if !found {
		return SKUStock{}, false
	}
	if result.Warehouses == nil {
		result.Warehouses = []StockView{}
	}
	return result, true
}

func (s *Store) Reserve(sku string, quantity int, warehouseID string) (ReservationView, error) {
	s.mu.Lock()
	defer s.mu.Unlock()

	candidates := make([]int, 0)
	maxAvailable := -1
	for i := range s.stocks {
		st := &s.stocks[i]
		if !strings.EqualFold(st.SKU, sku) {
			continue
		}
		if warehouseID != "" && !strings.EqualFold(st.WarehouseID, warehouseID) {
			continue
		}
		candidates = append(candidates, i)
		if st.Available > maxAvailable {
			maxAvailable = st.Available
		}
	}
	if len(candidates) == 0 {
		if warehouseID != "" {
			return ReservationView{}, fmt.Errorf("%w: SKU %s 在仓库 %s 无库存记录", ErrSKUNotFound, sku, warehouseID)
		}
		return ReservationView{}, fmt.Errorf("%w: SKU %s", ErrSKUNotFound, sku)
	}

	picked := -1
	for _, idx := range candidates {
		if s.stocks[idx].Available >= quantity {
			picked = idx
			break
		}
	}
	if picked == -1 {
		return ReservationView{}, fmt.Errorf("%w: SKU %s 需要 %d，可用 %d", ErrInsufficientStock, sku, quantity, maxAvailable)
	}

	st := &s.stocks[picked]
	st.Available -= quantity
	st.Reserved += quantity
	now := clock.NowString()
	st.UpdatedAt = now

	s.seq++
	res := &Reservation{
		ReservationID: fmt.Sprintf("RSV-%s-%04d", clock.DateStamp(), s.seq),
		SKU:           st.SKU,
		ProductID:     st.ProductID,
		WarehouseID:   st.WarehouseID,
		WarehouseName: st.WarehouseName,
		Quantity:      quantity,
		Status:        ReservationReserved,
		CreatedAt:     now,
		UpdatedAt:     now,
	}
	s.reservations[res.ReservationID] = res
	return ReservationView{Reservation: *res, RemainingAvailable: st.Available}, nil
}

func (s *Store) Release(reservationID string) (ReservationView, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.finishReservationLocked(reservationID, ReservationReleased)
}

func (s *Store) Confirm(reservationID string) (ReservationView, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.finishReservationLocked(reservationID, ReservationConfirmed)
}

func (s *Store) finishReservationLocked(reservationID, targetStatus string) (ReservationView, error) {
	res, ok := s.reservations[reservationID]
	if !ok {
		return ReservationView{}, fmt.Errorf("%w: %s", ErrReservationNotFound, reservationID)
	}
	if res.Status != ReservationReserved {
		return ReservationView{}, fmt.Errorf("%w: 预约单 %s 当前状态 %s", ErrInvalidReservation, reservationID, res.Status)
	}
	st := s.findStockLocked(res.SKU, res.WarehouseID)
	if st == nil {
		return ReservationView{}, fmt.Errorf("%w: %s @ %s", ErrSKUNotFound, res.SKU, res.WarehouseID)
	}

	now := clock.NowString()
	if targetStatus == ReservationReleased {
		st.Available += res.Quantity
	}
	st.Reserved -= res.Quantity
	if st.Reserved < 0 {
		st.Reserved = 0
	}
	st.UpdatedAt = now
	res.Status = targetStatus
	res.UpdatedAt = now
	return ReservationView{Reservation: *res, RemainingAvailable: st.Available}, nil
}

func (s *Store) findStockLocked(sku, warehouseID string) *Stock {
	for i := range s.stocks {
		st := &s.stocks[i]
		if strings.EqualFold(st.SKU, sku) && strings.EqualFold(st.WarehouseID, warehouseID) {
			return st
		}
	}
	return nil
}
