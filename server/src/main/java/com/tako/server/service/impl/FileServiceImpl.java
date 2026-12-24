package com.tako.server.service.impl;

import com.tako.server.common.BusinessException;
import com.tako.server.common.ErrorCodes;
import com.tako.server.entity.FileObjectDO;
import com.tako.server.mapper.FileObjectMapper;
import com.tako.server.service.FileService;
import com.tako.server.vo.FileContentVO;
import java.util.Base64;
import org.springframework.stereotype.Service;

@Service
public class FileServiceImpl implements FileService {

  private final FileObjectMapper fileObjectMapper;

  public FileServiceImpl(FileObjectMapper fileObjectMapper) {
    this.fileObjectMapper = fileObjectMapper;
  }

  /** 查询文件记录并将二进制内容编码为 Base64。 */
  @Override
  public FileContentVO getContent(String fileId) {
    FileObjectDO file = fileObjectMapper.selectById(fileId);
    if (file == null || file.getContent() == null) {
      throw new BusinessException(ErrorCodes.NOT_FOUND, 404, "文件不存在");
    }
    int size = file.getSizeBytes() == null ? file.getContent().length : file.getSizeBytes();
    return new FileContentVO(
        file.getId(),
        file.getName(),
        file.getMime(),
        size,
        Base64.getEncoder().encodeToString(file.getContent()));
  }
}
