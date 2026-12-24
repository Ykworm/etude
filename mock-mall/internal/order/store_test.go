package order

import (
	"errors"
	"strings"
	"testing"
)

func TestCreateAndTransitions(t *testing.T) {
	s := &Store{}

	created := s.Create("U-1", []OrderItem{
		{SKU: "SKU-1", Quantity: 2, UnitPrice: 19.99},
	}, "测试订单")
	if created.Status != StatusPendingPayment {
		t.Fatalf("expected PENDING_PAYMENT, got %s", created.Status)
	}
	if created.TotalAmount != 39.98 || created.Items[0].Subtotal != 39.98 {
		t.Fatalf("unexpected amounts: %+v", created)
	}
	if !strings.HasPrefix(created.OrderID, "ORD-") {
		t.Fatalf("unexpected order id: %s", created.OrderID)
	}

	paid, err := s.Transition(created.OrderID, "pay")
	if err != nil || paid.Status != StatusPaid {
		t.Fatalf("pay failed: %v, %+v", err, paid)
	}
	if _, err := s.Transition(created.OrderID, "cancel"); !errors.Is(err, ErrInvalidTransition) {
		t.Fatalf("expected invalid transition, got %v", err)
	}
	shipped, err := s.Transition(created.OrderID, "ship")
	if err != nil || shipped.Status != StatusShipped {
		t.Fatalf("ship failed: %v, %+v", err, shipped)
	}
	completed, err := s.Transition(created.OrderID, "complete")
	if err != nil || completed.Status != StatusCompleted {
		t.Fatalf("complete failed: %v, %+v", err, completed)
	}
}

func TestCancelAndNotFound(t *testing.T) {
	s := &Store{}
	created := s.Create("U-1", []OrderItem{{SKU: "SKU-1", Quantity: 1, UnitPrice: 10}}, "")
	cancelled, err := s.Transition(created.OrderID, "cancel")
	if err != nil || cancelled.Status != StatusCancelled {
		t.Fatalf("cancel failed: %v, %+v", err, cancelled)
	}
	if _, err := s.Transition("ORD-404", "pay"); !errors.Is(err, ErrOrderNotFound) {
		t.Fatalf("expected order not found, got %v", err)
	}
}
