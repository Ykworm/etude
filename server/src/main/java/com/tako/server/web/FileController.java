package com.tako.server.web;

import com.tako.server.store.Store;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文档图片读取：GET /api/files/{fileId}（内嵌文件存储的「读」这一半，上传在 DocumentController）。
 *
 * <p>这里不校验登录：富文本里的 {@code <img src>} 没法带 Authorization 头（前端令牌在
 * sessionStorage），第一版把「随机 ID 不可枚举」当访问凭证；只存位图图片（上传时按文件头校验，
 * 不接受 SVG），响应带 nosniff，避免被浏览器当成 HTML 执行。边界写在 README「已知简化与边界」。
 */
@RestController
public class FileController {

  private final Store store;

  public FileController(Store store) {
    this.store = store;
  }

  @GetMapping("/api/files/{fileId}")
  public ResponseEntity<byte[]> read(@PathVariable String fileId) {
    Store.FileObject f = store.findFile(fileId);
    if (f == null) {
      throw new ApiException("40401", 404, "文件不存在");
    }
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(f.mime()))
        .header("X-Content-Type-Options", "nosniff")
        .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
        .contentLength(f.content().length)
        .body(f.content());
  }
}
