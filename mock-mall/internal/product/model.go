package product

type Product struct {
	ProductID   string            `json:"productId"`
	SKU         string            `json:"sku"`
	Name        string            `json:"name"`
	Category    string            `json:"category"`
	Brand       string            `json:"brand"`
	Description string            `json:"description"`
	Price       float64           `json:"price"`
	Currency    string            `json:"currency"`
	Status      string            `json:"status"`
	Tags        []string          `json:"tags"`
	Attributes  map[string]string `json:"attributes"`
	CreatedAt   string            `json:"createdAt"`
	UpdatedAt   string            `json:"updatedAt"`
}

type Category struct {
	Name         string `json:"name"`
	ProductCount int    `json:"productCount"`
}

type Filter struct {
	Query    string
	Category string
	Status   string
}
