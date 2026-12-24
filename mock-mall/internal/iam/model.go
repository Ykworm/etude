package iam

type Account struct {
	AccountID string   `json:"accountId"`
	Username  string   `json:"username"`
	Password  string   `json:"password"`
	UserID    string   `json:"userId"`
	Name      string   `json:"name"`
	Status    string   `json:"status"`
	TenantID  string   `json:"tenantId"`
	Roles     []string `json:"roles"`
}

type AccountView struct {
	AccountID string   `json:"accountId"`
	Username  string   `json:"username"`
	UserID    string   `json:"userId"`
	Name      string   `json:"name"`
	Status    string   `json:"status"`
	TenantID  string   `json:"tenantId"`
	Roles     []string `json:"roles"`
}

type AccountDetail struct {
	AccountView
	Permissions []string `json:"permissions"`
}

type AccountPermissions struct {
	AccountID   string   `json:"accountId"`
	Roles       []string `json:"roles"`
	Permissions []string `json:"permissions"`
}

type Role struct {
	RoleID      string   `json:"roleId"`
	Name        string   `json:"name"`
	Description string   `json:"description"`
	Permissions []string `json:"permissions"`
}

type Permission struct {
	Permission  string `json:"permission"`
	Description string `json:"description"`
}

type Tenant struct {
	TenantID string `json:"tenantId"`
	Name     string `json:"name"`
}

type File struct {
	Accounts    []Account    `json:"accounts"`
	Roles       []Role       `json:"roles"`
	Permissions []Permission `json:"permissions"`
	Tenants     []Tenant     `json:"tenants"`
}

type SessionInfo struct {
	Active      bool     `json:"active"`
	AccountID   string   `json:"accountId,omitempty"`
	Username    string   `json:"username,omitempty"`
	UserID      string   `json:"userId,omitempty"`
	Name        string   `json:"name,omitempty"`
	TenantID    string   `json:"tenantId,omitempty"`
	Roles       []string `json:"roles,omitempty"`
	Permissions []string `json:"permissions,omitempty"`
	ExpiresAt   string   `json:"expiresAt,omitempty"`
}

type LoginResult struct {
	Token       string      `json:"token"`
	TokenType   string      `json:"tokenType"`
	ExpiresIn   int         `json:"expiresIn"`
	ExpiresAt   string      `json:"expiresAt"`
	Account     AccountView `json:"account"`
	Roles       []string    `json:"roles"`
	Permissions []string    `json:"permissions"`
}

type CheckResult struct {
	AccountID  string   `json:"accountId"`
	Permission string   `json:"permission"`
	Allowed    bool     `json:"allowed"`
	Roles      []string `json:"roles"`
	MatchedBy  string   `json:"matchedBy,omitempty"`
}

type AccountFilter struct {
	Query    string
	Status   string
	Role     string
	TenantID string
}
