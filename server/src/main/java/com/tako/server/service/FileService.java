package com.tako.server.service;

import com.tako.server.vo.FileContentVO;

/** 文档图片读取。 */
public interface FileService {

  FileContentVO getContent(String fileId);
}
