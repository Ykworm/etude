package iam

import (
	"crypto/rand"
	"encoding/hex"
	"errors"
	"fmt"
	"sort"
	"strings"
	"sync"
	"time"

	"tako-j/mock-mall/internal/clock"
	"tako-j/mock-mall/internal/jsonfile"
)

const (
	StatusActive   = "ACTIVE"
	StatusDisabled = "DISABLED"
	TokenTTL       = 2 * time.Hour
)

var (
	ErrAccountNotFound = errors.New("账号不存在")
	ErrInvalidPassword = errors.New("用户名或密码错误")
	ErrAccountDisabled = errors.New("账号已停用")
)

type session struct {
	AccountID string
	ExpiresAt time.Time
}

type Store struct {
	mu          sync.RWMutex
	accounts    []Account
	roles       []Role
	permissions []Permission
	tenants     []Tenant
	sessions    map[string]session
}

func LoadStore(path string) (*Store, error) {
	file, err := jsonfile.LoadObject[File](path)
	if err != nil {
		return nil, err
	}
	for i := range file.Accounts {
		if file.Accounts[i].Roles == nil {
			file.Accounts[i].Roles = []string{}
		}
	}
	for i := range file.Roles {
		if file.Roles[i].Permissions == nil {
			file.Roles[i].Permissions = []string{}
		}
	}
	sort.Slice(file.Accounts, func(i, j int) bool { return file.Accounts[i].AccountID < file.Accounts[j].AccountID })
	sort.Slice(file.Roles, func(i, j int) bool { return file.Roles[i].RoleID < file.Roles[j].RoleID })
	return &Store{
		accounts:    file.Accounts,
		roles:       file.Roles,
		permissions: file.Permissions,
		tenants:     file.Tenants,
		sessions:    make(map[string]session),
	}, nil
}

func newToken() (string, error) {
	var b [24]byte
	if _, err := rand.Read(b[:]); err != nil {
		return "", fmt.Errorf("生成令牌失败: %w", err)
	}
	return "mt_" + hex.EncodeToString(b[:]), nil
}

func toAccountView(a Account) AccountView {
	roles := make([]string, len(a.Roles))
	copy(roles, a.Roles)
	return AccountView{
		AccountID: a.AccountID,
		Username:  a.Username,
		UserID:    a.UserID,
		Name:      a.Name,
		Status:    a.Status,
		TenantID:  a.TenantID,
		Roles:     roles,
	}
}

func (s *Store) findAccountLocked(idOrUsername string) *Account {
	for i := range s.accounts {
		a := &s.accounts[i]
		if strings.EqualFold(a.AccountID, idOrUsername) || strings.EqualFold(a.Username, idOrUsername) {
			return a
		}
	}
	return nil
}

func (s *Store) permissionsLocked(a *Account) (roles []string, permissions []string) {
	roles = make([]string, len(a.Roles))
	copy(roles, a.Roles)

	seen := make(map[string]bool)
	permissions = make([]string, 0)
	for _, roleID := range a.Roles {
		for _, role := range s.roles {
			if role.RoleID != roleID {
				continue
			}
			for _, p := range role.Permissions {
				if !seen[p] {
					seen[p] = true
					permissions = append(permissions, p)
				}
			}
			break
		}
	}
	return roles, permissions
}

func (s *Store) Authenticate(username, password string) (LoginResult, error) {
	s.mu.Lock()
	defer s.mu.Unlock()

	var account *Account
	for i := range s.accounts {
		if strings.EqualFold(s.accounts[i].Username, username) {
			account = &s.accounts[i]
			break
		}
	}
	if account == nil {
		return LoginResult{}, ErrAccountNotFound
	}
	if account.Status != StatusActive {
		return LoginResult{}, ErrAccountDisabled
	}
	if account.Password != password {
		return LoginResult{}, ErrInvalidPassword
	}

	now := time.Now()
	for token, sess := range s.sessions {
		if now.After(sess.ExpiresAt) {
			delete(s.sessions, token)
		}
	}
	token, err := newToken()
	if err != nil {
		return LoginResult{}, err
	}
	expiresAt := now.Add(TokenTTL)
	s.sessions[token] = session{AccountID: account.AccountID, ExpiresAt: expiresAt}

	roles, perms := s.permissionsLocked(account)
	return LoginResult{
		Token:       token,
		TokenType:   "Bearer",
		ExpiresIn:   int(TokenTTL.Seconds()),
		ExpiresAt:   clock.Format(expiresAt),
		Account:     toAccountView(*account),
		Roles:       roles,
		Permissions: perms,
	}, nil
}

func (s *Store) ValidateToken(token string) (SessionInfo, bool) {
	s.mu.RLock()
	defer s.mu.RUnlock()

	sess, ok := s.sessions[token]
	if !ok || time.Now().After(sess.ExpiresAt) {
		return SessionInfo{Active: false}, false
	}
	account := s.findAccountLocked(sess.AccountID)
	if account == nil || account.Status != StatusActive {
		return SessionInfo{Active: false}, false
	}
	roles, perms := s.permissionsLocked(account)
	return SessionInfo{
		Active:      true,
		AccountID:   account.AccountID,
		Username:    account.Username,
		UserID:      account.UserID,
		Name:        account.Name,
		TenantID:    account.TenantID,
		Roles:       roles,
		Permissions: perms,
		ExpiresAt:   clock.Format(sess.ExpiresAt),
	}, true
}

func (s *Store) RevokeToken(token string) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	sess, ok := s.sessions[token]
	if !ok || time.Now().After(sess.ExpiresAt) {
		delete(s.sessions, token)
		return false
	}
	delete(s.sessions, token)
	return true
}

func (s *Store) Check(accountID, permission string) (CheckResult, bool) {
	s.mu.RLock()
	defer s.mu.RUnlock()

	account := s.findAccountLocked(accountID)
	if account == nil {
		return CheckResult{}, false
	}
	roles, perms := s.permissionsLocked(account)
	result := CheckResult{AccountID: account.AccountID, Permission: permission, Roles: roles}
	if account.Status != StatusActive {
		return result, true
	}
	for _, p := range perms {
		if p == "*" {
			result.Allowed = true
			result.MatchedBy = "*"
			return result, true
		}
	}
	for _, p := range perms {
		if p == permission {
			result.Allowed = true
			result.MatchedBy = permission
			return result, true
		}
	}
	return result, true
}

func (s *Store) GetAccount(idOrUsername string) (AccountDetail, bool) {
	s.mu.RLock()
	defer s.mu.RUnlock()

	account := s.findAccountLocked(idOrUsername)
	if account == nil {
		return AccountDetail{}, false
	}
	_, perms := s.permissionsLocked(account)
	return AccountDetail{AccountView: toAccountView(*account), Permissions: perms}, true
}

func (s *Store) AccountPermissions(accountID string) (AccountPermissions, bool) {
	s.mu.RLock()
	defer s.mu.RUnlock()

	account := s.findAccountLocked(accountID)
	if account == nil {
		return AccountPermissions{}, false
	}
	roles, perms := s.permissionsLocked(account)
	return AccountPermissions{AccountID: account.AccountID, Roles: roles, Permissions: perms}, true
}

func (s *Store) ListAccounts(f AccountFilter) []AccountView {
	s.mu.RLock()
	defer s.mu.RUnlock()

	q := strings.ToLower(strings.TrimSpace(f.Query))
	out := make([]AccountView, 0, len(s.accounts))
	for _, a := range s.accounts {
		if f.Status != "" && !strings.EqualFold(a.Status, f.Status) {
			continue
		}
		if f.TenantID != "" && !strings.EqualFold(a.TenantID, f.TenantID) {
			continue
		}
		if f.Role != "" && !hasRole(a, f.Role) {
			continue
		}
		if q != "" && !matchesAccount(a, q) {
			continue
		}
		out = append(out, toAccountView(a))
	}
	return out
}

func hasRole(a Account, roleID string) bool {
	for _, r := range a.Roles {
		if strings.EqualFold(r, roleID) {
			return true
		}
	}
	return false
}

func matchesAccount(a Account, q string) bool {
	for _, field := range []string{a.AccountID, a.Username, a.Name, a.UserID, a.TenantID} {
		if strings.Contains(strings.ToLower(field), q) {
			return true
		}
	}
	return false
}

func (s *Store) ListRoles() []Role {
	s.mu.RLock()
	defer s.mu.RUnlock()
	out := make([]Role, len(s.roles))
	copy(out, s.roles)
	return out
}

func (s *Store) ListPermissions() []Permission {
	s.mu.RLock()
	defer s.mu.RUnlock()
	out := make([]Permission, len(s.permissions))
	copy(out, s.permissions)
	return out
}

func (s *Store) ListTenants() []Tenant {
	s.mu.RLock()
	defer s.mu.RUnlock()
	out := make([]Tenant, len(s.tenants))
	copy(out, s.tenants)
	return out
}
