package com.tako.server.service;

import com.tako.server.vo.FileContentVO;

/** 文档图片读取。 */
public interface FileService {

  /** 按文件 ID 读取图片元数据并将二进制转为标准 Base64 返回。 */
  FileContentVO getContent(String fileId);
}
