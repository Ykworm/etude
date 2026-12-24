package iam

import (
	"errors"
	"testing"
)

func newTestStore() *Store {
	return &Store{
		accounts: []Account{
			{AccountID: "A-1", Username: "alice", Password: "pw", Name: "Alice", Status: StatusActive, Roles: []string{"customer"}},
			{AccountID: "A-2", Username: "root", Password: "pw", Name: "Root", Status: StatusActive, Roles: []string{"admin"}},
			{AccountID: "A-3", Username: "disabled", Password: "pw", Name: "Disabled", Status: StatusDisabled, Roles: []string{"customer"}},
		},
		roles: []Role{
			{RoleID: "customer", Permissions: []string{"product:read", "order:read"}},
			{RoleID: "admin", Permissions: []string{"*"}},
		},
		sessions: make(map[string]session),
	}
}

func TestLoginValidateRevoke(t *testing.T) {
	s := newTestStore()

	res, err := s.Authenticate("alice", "pw")
	if err != nil {
		t.Fatalf("login failed: %v", err)
	}
	if len(res.Permissions) != 2 {
		t.Fatalf("unexpected permissions: %+v", res.Permissions)
	}

	info, ok := s.ValidateToken(res.Token)
	if !ok || !info.Active || info.AccountID != "A-1" {
		t.Fatalf("unexpected introspect result: %+v, ok=%v", info, ok)
	}
	if !s.RevokeToken(res.Token) {
		t.Fatal("revoke should succeed")
	}
	if _, ok := s.ValidateToken(res.Token); ok {
		t.Fatal("token should be invalid after revoke")
	}

	if _, err := s.Authenticate("alice", "bad"); !errors.Is(err, ErrInvalidPassword) {
		t.Fatalf("expected invalid password, got %v", err)
	}
	if _, err := s.Authenticate("disabled", "pw"); !errors.Is(err, ErrAccountDisabled) {
		t.Fatalf("expected disabled account, got %v", err)
	}
}

func TestCheckPermissions(t *testing.T) {
	s := newTestStore()

	allowed, ok := s.Check("A-1", "order:read")
	if !ok || !allowed.Allowed || allowed.MatchedBy != "order:read" {
		t.Fatalf("unexpected check result: %+v, ok=%v", allowed, ok)
	}
	denied, ok := s.Check("A-1", "order:update")
	if !ok || denied.Allowed {
		t.Fatalf("expected denied, got %+v, ok=%v", denied, ok)
	}
	wildcard, ok := s.Check("A-2", "iam:write")
	if !ok || !wildcard.Allowed || wildcard.MatchedBy != "*" {
		t.Fatalf("expected wildcard allow, got %+v, ok=%v", wildcard, ok)
	}
	disabled, ok := s.Check("A-3", "order:read")
	if !ok || disabled.Allowed {
		t.Fatalf("disabled account should not be allowed: %+v, ok=%v", disabled, ok)
	}
}
