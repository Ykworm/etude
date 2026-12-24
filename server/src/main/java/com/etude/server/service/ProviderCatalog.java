package com.etude.server.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.etude.server.vo.ProviderOptionVO;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 可配置供应商目录。内容来自 {@code provider-catalog.json}，网站启动和添加密钥时按这份列表对齐网关。
 *
 * <p>OpenAI 协议的自定义供应商要把主机根写进 {@code baseUrl}。Bifrost 会在后面拼接 {@code
 * /v1/chat/completions}；若目录里写成官方 SDK 的 {@code .../v1}，加载时去掉末尾 {@code /v1}。
 */
@Component
public class ProviderCatalog {

  private static final Pattern ID = Pattern.compile("^[a-z][a-z0-9-]{0,62}$");
  private static final String RESOURCE = "provider-catalog.json";

  private final Map<String, ProviderCatalogEntry> entries;

  public ProviderCatalog(ObjectMapper objectMapper) {
    this.entries = load(objectMapper);
  }

  /** 判断供应商编号是否在目录中。 */
  public boolean contains(String provider) {
    return provider != null && entries.containsKey(provider);
  }

  /** 获取目录项，不存在则抛出 IllegalArgumentException。 */
  public ProviderCatalogEntry require(String provider) {
    ProviderCatalogEntry entry = provider == null ? null : entries.get(provider);
    if (entry == null) {
      throw new IllegalArgumentException("供应商不在可配置目录中");
    }
    return entry;
  }

  /** 按编号查找目录项，不存在返回 null。 */
  public ProviderCatalogEntry find(String provider) {
    return provider == null ? null : entries.get(provider);
  }

  /** 获取供应商展示名称，未知供应商回退返回原编号。 */
  public String displayName(String provider) {
    if (provider == null) {
      return "";
    }
    ProviderCatalogEntry entry = entries.get(provider);
    return entry == null ? provider : entry.name();
  }

  /** 返回全部供应商目录条目。 */
  public List<ProviderCatalogEntry> all() {
    return List.copyOf(entries.values());
  }

  /** 转换为前端下拉框所需的选项列表。 */
  public List<ProviderOptionVO> options() {
    List<ProviderOptionVO> options = new ArrayList<>();
    for (ProviderCatalogEntry entry : entries.values()) {
      options.add(
          new ProviderOptionVO(
              entry.id(),
              entry.name(),
              entry.baseUrlLocked() ? entry.baseUrl() : "",
              entry.baseUrlLocked(),
              entry.keyHint() == null ? "" : entry.keyHint()));
    }
    return options;
  }

  /** 从 classpath 读取并校验 provider-catalog.json。 */
  private static Map<String, ProviderCatalogEntry> load(ObjectMapper objectMapper) {
    ClassPathResource resource = new ClassPathResource(RESOURCE);
    if (!resource.exists()) {
      throw new IllegalStateException("缺少供应商目录 " + RESOURCE);
    }
    List<RawEntry> raw;
    try (InputStream in = resource.getInputStream()) {
      raw = objectMapper.readValue(in, new TypeReference<List<RawEntry>>() {});
    } catch (IOException e) {
      throw new IllegalStateException("供应商目录无法读取", e);
    }
    if (raw == null || raw.isEmpty()) {
      throw new IllegalStateException("供应商目录不能为空");
    }
    Map<String, ProviderCatalogEntry> loaded = new LinkedHashMap<>();
    for (RawEntry item : raw) {
      ProviderCatalogEntry entry = normalize(item);
      if (loaded.put(entry.id(), entry) != null) {
        throw new IllegalStateException("供应商目录编号重复：" + entry.id());
      }
    }
    return loaded;
  }

  /** 校验并归一化单条供应商目录配置。 */
  private static ProviderCatalogEntry normalize(RawEntry item) {
    if (item == null || item.id == null || item.id.isBlank()) {
      throw new IllegalStateException("供应商目录缺少 id");
    }
    String id = item.id.trim();
    if (!ID.matcher(id).matches()) {
      throw new IllegalStateException("供应商编号不合法：" + id);
    }
    String name = item.name == null ? "" : item.name.trim();
    if (name.isEmpty()) {
      throw new IllegalStateException("供应商缺少名称：" + id);
    }
    String baseType = item.baseProviderType == null ? "" : item.baseProviderType.trim().toLowerCase(Locale.ROOT);
    String baseUrl = normalizeBaseUrl(item.baseUrl, baseType);
    List<String> prefixes = new ArrayList<>();
    if (item.keyPrefixes != null) {
      for (String prefix : item.keyPrefixes) {
        if (prefix != null && !prefix.isBlank()) {
          prefixes.add(prefix.trim());
        }
      }
    }
    if (!baseType.isEmpty() && baseUrl.isEmpty()) {
      throw new IllegalStateException("自定义供应商必须配置 baseUrl：" + id);
    }
    String hint = item.keyHint == null ? "" : item.keyHint.trim();
    return new ProviderCatalogEntry(id, name, baseType, baseUrl, List.copyOf(prefixes), hint);
  }

  /** 去掉末尾斜杠及 OpenAI 协议目录自带的 /v1 后缀。 */
  private static String normalizeBaseUrl(String raw, String baseType) {
    if (raw == null || raw.isBlank()) {
      return "";
    }
    String url = raw.trim();
    while (url.endsWith("/")) {
      url = url.substring(0, url.length() - 1);
    }
    if ("openai".equals(baseType) && url.endsWith("/v1")) {
      url = url.substring(0, url.length() - 3);
    }
    return url;
  }

  private static final class RawEntry {
    public String id;
    public String name;
    public String baseProviderType;
    public String baseUrl;
    public List<String> keyPrefixes;
    public String keyHint;
  }
}
