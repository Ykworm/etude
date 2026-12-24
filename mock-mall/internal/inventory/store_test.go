package inventory

import (
	"errors"
	"testing"
)

func newTestStore() *Store {
	return &Store{
		stocks: []Stock{
			{SKU: "SKU-1", ProductID: "P-1", WarehouseID: "WH-A", WarehouseName: "A仓", Available: 10, SafetyStock: 2},
			{SKU: "SKU-1", ProductID: "P-1", WarehouseID: "WH-B", WarehouseName: "B仓", Available: 3, SafetyStock: 5},
		},
		reservations: make(map[string]*Reservation),
	}
}

func TestReserveReleaseConfirm(t *testing.T) {
	s := newTestStore()

	res, err := s.Reserve("SKU-1", 4, "")
	if err != nil {
		t.Fatalf("reserve failed: %v", err)
	}
	if res.WarehouseID != "WH-A" {
		t.Fatalf("expected WH-A, got %s", res.WarehouseID)
	}
	if res.RemainingAvailable != 6 {
		t.Fatalf("expected remaining 6, got %d", res.RemainingAvailable)
	}

	if _, err := s.Reserve("SKU-1", 10, ""); !errors.Is(err, ErrInsufficientStock) {
		t.Fatalf("expected insufficient stock, got %v", err)
	}

	released, err := s.Release(res.ReservationID)
	if err != nil {
		t.Fatalf("release failed: %v", err)
	}
	if released.Status != ReservationReleased || released.RemainingAvailable != 10 {
		t.Fatalf("unexpected release result: %+v", released)
	}
	if _, err := s.Release(res.ReservationID); !errors.Is(err, ErrInvalidReservation) {
		t.Fatalf("expected invalid reservation, got %v", err)
	}

	res2, err := s.Reserve("SKU-1", 3, "WH-B")
	if err != nil {
		t.Fatalf("reserve in WH-B failed: %v", err)
	}
	confirmed, err := s.Confirm(res2.ReservationID)
	if err != nil {
		t.Fatalf("confirm failed: %v", err)
	}
	if confirmed.Status != ReservationConfirmed || confirmed.RemainingAvailable != 0 {
		t.Fatalf("unexpected confirm result: %+v", confirmed)
	}
}

func TestReserveUnknownSKU(t *testing.T) {
	s := newTestStore()
	if _, err := s.Reserve("SKU-404", 1, ""); !errors.Is(err, ErrSKUNotFound) {
		t.Fatalf("expected sku not found, got %v", err)
	}
}
