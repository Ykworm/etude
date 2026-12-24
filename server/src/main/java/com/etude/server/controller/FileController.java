package com.etude.server.controller;

import com.etude.server.common.Result;
import com.etude.server.service.FileService;
import com.etude.server.vo.FileContentVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文档图片读取：GET /api/files/{fileId}。
 *
 * <p>接口返回统一 {@link Result}，图片内容放在 {@code data.contentBase64}，不再直接输出二进制。
 * 这里不校验登录：正文里保存的是随机文件地址，第一版把「随机 ID 不可枚举」当访问凭证。
 * 只存位图图片（上传时按文件头校验，不接受 SVG）。
 */
@RestController
public class FileController {

  private final FileService fileService;

  public FileController(FileService fileService) {
    this.fileService = fileService;
  }

  /** 按随机文件 ID 读取图片元数据与 Base64 编码内容。 */
  @GetMapping("/api/files/{fileId}")
  public Result<FileContentVO> read(@PathVariable String fileId) {
    return Result.ok(fileService.getContent(fileId));
  }
}
