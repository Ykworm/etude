package com.etude.server.vo;

/** 文档图片上传成功返回。url 仍指向读图接口，正文里继续存这个地址。 */
public record ImageUploadVO(String id, String url, String name, String mime, int size) {}
