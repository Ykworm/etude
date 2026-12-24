package clock

import "time"

const Layout = "2006-01-02 15:04:05"

var shanghai = time.FixedZone("Asia/Shanghai", 8*3600)

func Now() time.Time {
	return time.Now().In(shanghai)
}

func NowString() string {
	return Now().Format(Layout)
}

func Format(t time.Time) string {
	return t.In(shanghai).Format(Layout)
}

func DateStamp() string {
	return Now().Format("20060102")
}
