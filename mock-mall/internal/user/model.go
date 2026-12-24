package user

type Address struct {
	AddressID string `json:"addressId"`
	Receiver  string `json:"receiver"`
	Phone     string `json:"phone"`
	Province  string `json:"province"`
	City      string `json:"city"`
	District  string `json:"district"`
	Detail    string `json:"detail"`
	IsDefault bool   `json:"isDefault"`
}

type User struct {
	UserID      string    `json:"userId"`
	Username    string    `json:"username"`
	Name        string    `json:"name"`
	Email       string    `json:"email"`
	Phone       string    `json:"phone"`
	Department  string    `json:"department"`
	MemberLevel string    `json:"memberLevel"`
	Status      string    `json:"status"`
	Addresses   []Address `json:"addresses"`
	CreatedAt   string    `json:"createdAt"`
}

type Filter struct {
	Query       string
	Department  string
	Status      string
	MemberLevel string
}
