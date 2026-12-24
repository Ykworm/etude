package jsonfile

import (
	"encoding/json"
	"fmt"
	"os"
)

// LoadSlice 读取 JSON 数组文件。空文件或 null 视为空数组。
func LoadSlice[T any](path string) ([]T, error) {
	b, err := os.ReadFile(path)
	if err != nil {
		return nil, fmt.Errorf("读取 %s 失败: %w", path, err)
	}
	var items []T
	if err := json.Unmarshal(b, &items); err != nil {
		return nil, fmt.Errorf("解析 %s 失败: %w", path, err)
	}
	if items == nil {
		items = []T{}
	}
	return items, nil
}

// LoadObject 读取单个 JSON 对象文件。
func LoadObject[T any](path string) (T, error) {
	var obj T
	b, err := os.ReadFile(path)
	if err != nil {
		return obj, fmt.Errorf("读取 %s 失败: %w", path, err)
	}
	if err := json.Unmarshal(b, &obj); err != nil {
		return obj, fmt.Errorf("解析 %s 失败: %w", path, err)
	}
	return obj, nil
}
