package httpx

import (
	"encoding/json"
	"net/http"
)

// 与 tako-j 网站一致的返回码约定，方便后续 MCP 工具直接透传。
const (
	CodeOK           = "0"
	CodeBadRequest   = "40001"
	CodeUnauthorized = "40101"
	CodeForbidden    = "40301"
	CodeNotFound     = "40401"
	CodeConflict     = "40901"
	CodeInternal     = "50000"
)

type Result struct {
	Code    string `json:"code"`
	Message string `json:"message"`
	Data    any    `json:"data"`
}

func Write(w http.ResponseWriter, status int, res Result) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(res)
}

func OK(w http.ResponseWriter, data any) {
	Write(w, http.StatusOK, Result{Code: CodeOK, Message: "ok", Data: data})
}

func Fail(w http.ResponseWriter, status int, code, message string) {
	Write(w, status, Result{Code: code, Message: message, Data: nil})
}

func BadRequest(w http.ResponseWriter, message string) {
	Fail(w, http.StatusBadRequest, CodeBadRequest, message)
}

func Unauthorized(w http.ResponseWriter, message string) {
	Fail(w, http.StatusUnauthorized, CodeUnauthorized, message)
}

func Forbidden(w http.ResponseWriter, message string) {
	Fail(w, http.StatusForbidden, CodeForbidden, message)
}

func NotFound(w http.ResponseWriter, message string) {
	Fail(w, http.StatusNotFound, CodeNotFound, message)
}

func Conflict(w http.ResponseWriter, message string) {
	Fail(w, http.StatusConflict, CodeConflict, message)
}

func Internal(w http.ResponseWriter, message string) {
	Fail(w, http.StatusInternalServerError, CodeInternal, message)
}
