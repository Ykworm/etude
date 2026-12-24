package inventory

type Stock struct {
	SKU           string `json:"sku"`
	ProductID     string `json:"productId"`
	WarehouseID   string `json:"warehouseId"`
	WarehouseName string `json:"warehouseName"`
	Available     int    `json:"available"`
	Reserved      int    `json:"reserved"`
	SafetyStock   int    `json:"safetyStock"`
	UpdatedAt     string `json:"updatedAt"`
}

type StockView struct {
	Stock
	LowStock bool `json:"lowStock"`
}

type SKUStock struct {
	SKU            string      `json:"sku"`
	ProductID      string      `json:"productId"`
	TotalAvailable int         `json:"totalAvailable"`
	TotalReserved  int         `json:"totalReserved"`
	Warehouses     []StockView `json:"warehouses"`
}

type Reservation struct {
	ReservationID string `json:"reservationId"`
	SKU           string `json:"sku"`
	ProductID     string `json:"productId"`
	WarehouseID   string `json:"warehouseId"`
	WarehouseName string `json:"warehouseName"`
	Quantity      int    `json:"quantity"`
	Status        string `json:"status"`
	CreatedAt     string `json:"createdAt"`
	UpdatedAt     string `json:"updatedAt"`
}

type ReservationView struct {
	Reservation
	RemainingAvailable int `json:"remainingAvailable"`
}

type Filter struct {
	SKU         string
	ProductID   string
	WarehouseID string
	LowStock    bool
	InStock     bool
}
