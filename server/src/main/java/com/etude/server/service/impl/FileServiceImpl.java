package com.etude.server.service.impl;

import com.etude.server.common.BusinessException;
import com.etude.server.common.ErrorCodes;
import com.etude.server.entity.FileObjectDO;
import com.etude.server.mapper.FileObjectMapper;
import com.etude.server.service.FileService;
import com.etude.server.vo.FileContentVO;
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
