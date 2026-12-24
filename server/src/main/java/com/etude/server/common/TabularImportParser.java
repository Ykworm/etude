package com.etude.server.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.springframework.web.multipart.MultipartFile;

/** 批量导入表格解析：支持 .csv 与 .xlsx，表头固定「姓名、账号、部门、邮箱」。 */
public final class TabularImportParser {

  private TabularImportParser() {}

  public record Row(int rowNumber, String name, String account, String department, String email) {}

  /** 解析上传的 CSV 或 XLSX 成员导入文件并校验表头。 */
  public static List<Row> parse(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw badFormat("导入文件为空", Map.of("expectedColumns", BizConstants.IMPORT_COLUMNS));
    }
    if (file.getSize() > BizConstants.IMPORT_MAX_BYTES) {
      throw badFormat(
          "导入文件不能超过 " + BizConstants.IMPORT_MAX_MB + "MB",
          Map.of("maxMb", BizConstants.IMPORT_MAX_MB));
    }
    String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException e) {
      throw badFormat("读取导入文件失败", Map.of("expectedColumns", BizConstants.IMPORT_COLUMNS));
    }
    List<List<String>> table;
    if (filename.endsWith(".csv")) {
      table = parseCsv(bytes);
    } else if (filename.endsWith(".xlsx")) {
      table = parseXlsx(bytes);
    } else {
      throw badFormat("只支持 .xlsx / .csv 文件", Map.of("expectedColumns", BizConstants.IMPORT_COLUMNS));
    }
    return toRows(table);
  }

  /** 将二维单元格表校验表头并转换为强类型行记录。 */
  private static List<Row> toRows(List<List<String>> table) {
    List<int[]> indexes = new ArrayList<>();
    String[] header = null;
    List<List<String>> dataRows = new ArrayList<>();
    // table 里每行是原始行号 + 单元格；header 取第一个非空行
    int headerIndex = -1;
    for (int i = 0; i < table.size(); i++) {
      List<String> cells = table.get(i);
      boolean blank = true;
      for (String c : cells) {
        if (c != null && !c.isBlank()) {
          blank = false;
          break;
        }
      }
      if (blank) {
        continue;
      }
      if (header == null) {
        header = new String[BizConstants.IMPORT_COLUMNS.size()];
        for (int c = 0; c < header.length; c++) {
          header[c] = c < cells.size() ? cells.get(c).trim() : "";
        }
        headerIndex = i;
        boolean matches = true;
        for (int c = 0; c < header.length; c++) {
          if (!BizConstants.IMPORT_COLUMNS.get(c).equals(header[c])) {
            matches = false;
            break;
          }
        }
        boolean extra = false;
        for (int c = header.length; c < cells.size(); c++) {
          if (cells.get(c) != null && !cells.get(c).isBlank()) {
            extra = true;
            break;
          }
        }
        if (!matches || extra) {
          throw badFormat(
              "表头列不合法，需要的列为：姓名、账号、部门、邮箱",
              Map.of("expectedColumns", BizConstants.IMPORT_COLUMNS));
        }
        continue;
      }
      dataRows.add(cells);
      indexes.add(new int[] {i});
    }
    if (header == null) {
      throw badFormat(
          "表头列不合法，需要的列为：姓名、账号、部门、邮箱",
          Map.of("expectedColumns", BizConstants.IMPORT_COLUMNS));
    }
    List<Row> rows = new ArrayList<>();
    for (int i = 0; i < dataRows.size(); i++) {
      List<String> cells = dataRows.get(i);
      int rowNumber = headerIndex >= 0 ? indexes.get(i)[0] + 1 : i + 2;
      String name = cell(cells, 0);
      String account = cell(cells, 1);
      String department = cell(cells, 2);
      String email = cell(cells, 3);
      rows.add(new Row(rowNumber, name, account, department, email));
    }
    return rows;
  }

  /** 安全读取指定列并去首尾空白。 */
  private static String cell(List<String> cells, int index) {
    if (index >= cells.size() || cells.get(index) == null) {
      return "";
    }
    return cells.get(index).trim();
  }

  /** 解析 UTF-8（含 BOM）CSV 文本，支持双引号转义与换行。 */
  private static List<List<String>> parseCsv(byte[] bytes) {
    String text = new String(bytes, StandardCharsets.UTF_8);
    if (text.startsWith("\uFEFF")) {
      text = text.substring(1);
    }
    List<List<String>> rows = new ArrayList<>();
    List<String> current = new ArrayList<>();
    StringBuilder field = new StringBuilder();
    boolean inQuotes = false;
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      if (inQuotes) {
        if (ch == '"') {
          if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
            field.append('"');
            i++;
          } else {
            inQuotes = false;
          }
        } else {
          field.append(ch);
        }
        continue;
      }
      if (ch == '"') {
        inQuotes = true;
      } else if (ch == ',') {
        current.add(field.toString());
        field.setLength(0);
      } else if (ch == '\n') {
        current.add(field.toString());
        field.setLength(0);
        rows.add(trimTrailingCr(current));
        current = new ArrayList<>();
      } else {
        field.append(ch);
      }
    }
    if (field.length() > 0 || !current.isEmpty()) {
      current.add(field.toString());
      rows.add(trimTrailingCr(current));
    }
    return rows;
  }

  /** 去掉 CRLF 行尾残留的回车符。 */
  private static List<String> trimTrailingCr(List<String> fields) {
    if (!fields.isEmpty()) {
      int last = fields.size() - 1;
      String v = fields.get(last);
      if (v.endsWith("\r")) {
        fields.set(last, v.substring(0, v.length() - 1));
      }
    }
    return fields;
  }

  /** 解析 XLSX 压缩包中的共享字符串与首个工作表。 */
  private static List<List<String>> parseXlsx(byte[] bytes) {
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      ZipEntry entry;
      byte[] sharedStringsBytes = null;
      byte[] sheetBytes = null;
      String sheetName = null;
      while ((entry = zip.getNextEntry()) != null) {
        String name = entry.getName();
        if ("xl/sharedStrings.xml".equals(name)) {
          sharedStringsBytes = readAll(zip);
        } else if (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
          if (sheetName == null || name.compareTo(sheetName) < 0) {
            sheetName = name;
            sheetBytes = readAll(zip);
          }
        }
      }
      if (sheetBytes == null) {
        throw badFormat("xlsx 文件里找不到工作表", Map.of("expectedColumns", BizConstants.IMPORT_COLUMNS));
      }
      List<String> sharedStrings =
          sharedStringsBytes == null ? List.of() : parseSharedStrings(sharedStringsBytes);
      return parseWorksheet(sheetBytes, sharedStrings);
    } catch (IOException | XMLStreamException e) {
      throw badFormat("xlsx 文件解析失败", Map.of("expectedColumns", BizConstants.IMPORT_COLUMNS));
    }
  }

  /** 读取输入流全部字节。 */
  private static byte[] readAll(InputStream in) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[4096];
    int n;
    while ((n = in.read(buf)) >= 0) {
      out.write(buf, 0, n);
    }
    return out.toByteArray();
  }

  /** 创建禁用 DTD 与外部实体的安全 XML 读取器（防 XXE）。 */
  private static XMLStreamReader newReader(byte[] bytes) throws XMLStreamException {
    XMLInputFactory factory = XMLInputFactory.newInstance();
    factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
    factory.setProperty("javax.xml.stream.isSupportingExternalEntities", false);
    return factory.createXMLStreamReader(new ByteArrayInputStream(bytes));
  }

  /** 解析 XLSX 共享字符串表（xl/sharedStrings.xml）。 */
  private static List<String> parseSharedStrings(byte[] bytes) throws XMLStreamException {
    List<String> strings = new ArrayList<>();
    XMLStreamReader reader = newReader(bytes);
    StringBuilder current = new StringBuilder();
    while (reader.hasNext()) {
      int event = reader.next();
      if (event == XMLStreamConstants.START_ELEMENT && "si".equals(reader.getLocalName())) {
        current = new StringBuilder();
      } else if (event == XMLStreamConstants.START_ELEMENT && "t".equals(reader.getLocalName())) {
        current.append(reader.getElementText());
      } else if (event == XMLStreamConstants.END_ELEMENT && "si".equals(reader.getLocalName())) {
        strings.add(current.toString());
      }
    }
    return strings;
  }

  /** 解析单个工作表 XML，按行列索引还原单元格文本。 */
  private static List<List<String>> parseWorksheet(byte[] bytes, List<String> sharedStrings)
      throws XMLStreamException {
    TreeMap<Integer, List<String>> rowsByNumber = new TreeMap<>(Comparator.naturalOrder());
    XMLStreamReader reader = newReader(bytes);
    int currentRow = -1;
    int currentCol = -1;
    String cellType = null;
    String cellRaw = "";
    StringBuilder inlineText = new StringBuilder();
    List<String> rowCells = null;
    while (reader.hasNext()) {
      int event = reader.next();
      if (event == XMLStreamConstants.START_ELEMENT) {
        String local = reader.getLocalName();
        if ("row".equals(local)) {
          String r = reader.getAttributeValue(null, "r");
          currentRow = r != null ? Integer.parseInt(r) : currentRow + 1;
          rowCells = new ArrayList<>();
        } else if ("c".equals(local) && rowCells != null) {
          String ref = reader.getAttributeValue(null, "r");
          currentCol = columnIndex(ref);
          cellType = reader.getAttributeValue(null, "t");
          cellRaw = "";
          inlineText = new StringBuilder();
        } else if ("v".equals(local) && rowCells != null) {
          cellRaw = reader.getElementText();
        } else if ("t".equals(local) && rowCells != null) {
          inlineText.append(reader.getElementText());
        }
      } else if (event == XMLStreamConstants.END_ELEMENT) {
        String local = reader.getLocalName();
        if ("c".equals(local) && rowCells != null) {
          String value = "";
          if ("s".equals(cellType) && !cellRaw.isBlank()) {
            try {
              int idx = Integer.parseInt(cellRaw.trim());
              value = idx >= 0 && idx < sharedStrings.size() ? sharedStrings.get(idx) : "";
            } catch (NumberFormatException ignored) {
              value = "";
            }
          } else if ("inlineStr".equals(cellType)) {
            value = inlineText.toString();
          } else {
            value = cellRaw;
          }
          while (rowCells.size() <= currentCol) {
            rowCells.add("");
          }
          if (currentCol >= 0) {
            rowCells.set(currentCol, value == null ? "" : value);
          }
          currentCol = -1;
          cellType = null;
        } else if ("row".equals(local) && rowCells != null) {
          rowsByNumber.put(currentRow, rowCells);
          rowCells = null;
        }
      }
    }
    List<List<String>> rows = new ArrayList<>();
    for (Map.Entry<Integer, List<String>> e : rowsByNumber.entrySet()) {
      rows.add(e.getValue());
    }
    return rows;
  }

  /** A → 0，B → 1，AA → 26；解析失败返回 -1。 */
  private static int columnIndex(String ref) {
    if (ref == null || ref.isBlank()) {
      return -1;
    }
    int index = 0;
    for (int i = 0; i < ref.length(); i++) {
      char ch = ref.charAt(i);
      if (ch >= 'A' && ch <= 'Z') {
        index = index * 26 + (ch - 'A' + 1);
      } else if (ch >= 'a' && ch <= 'z') {
        index = index * 26 + (ch - 'a' + 1);
      } else {
        break;
      }
    }
    return index - 1;
  }

  /** 构造导入格式错误异常（HTTP 400）。 */
  private static BusinessException badFormat(String message, Map<String, Object> details) {
    return new BusinessException(ErrorCodes.BAD_REQUEST, 400, message, details);
  }
}
