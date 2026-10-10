package com.filetransfer.service;

import com.filetransfer.model.FileMeta;
import org.springframework.stereotype.Service;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 批量下载归档：负责归档名、条目名规则，并把已校验的文件流式写入 ZIP。
 *
 * <p>不依赖 Spring Web（只依赖 {@link FileService} 解析存储路径），因此可以纯单元测试。
 * 约定：<b>不关闭</b>调用方传入的 {@code out}（容器负责关闭），结尾用 {@code finish()}
 * 写中央目录后 {@code flush()}；不使用 {@code close()}（会连带关闭容器输出流）。</p>
 */
@Service
public class ZipArchiveService {

    private static final int BUFFER_SIZE = 64 * 1024;
    private static final String FALLBACK_ENTRY_NAME = "file";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final FileService fileService;

    public ZipArchiveService(FileService fileService) {
        this.fileService = fileService;
    }

    /** 归档下载名：纯 ASCII，避免移动端与旧解析器对 filename* 的差异。 */
    public String archiveName(LocalDateTime now) {
        return "file-transfer-" + now.format(STAMP) + ".zip";
    }

    /**
     * 把文件逐个流式写入 ZIP（保留原始文件名，不保留目录结构）。
     *
     * @param files 已通过存在性 / 可见性校验的元数据，顺序即归档条目顺序
     * @param out   响应输出流；本方法只 flush，不 close
     */
    public void writeArchive(List<FileMeta> files, OutputStream out) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(out, BUFFER_SIZE), StandardCharsets.UTF_8);
        zip.setLevel(Deflater.DEFAULT_COMPRESSION);   // 全 DEFLATED：流式友好，无需预知 CRC / 大小
        // ZIP64 无需显式开关：JDK 的 ZipOutputStream 在条目大小或偏移 ≥ 4GB-1（ZIP64_MAGICVAL）时
        // 自动写入 "version needed 4.5" 与 ZIP64 extra 字段；只有 -Djdk.util.zip.inhibitZip64=true 才会关闭。
        Set<String> usedNames = new HashSet<>();
        for (FileMeta meta : files) {
            String entryName = uniqueEntryName(sanitizeEntryName(meta.getOriginalName()), usedNames);
            zip.putNextEntry(new ZipEntry(entryName));
            try (InputStream in = Files.newInputStream(fileService.resolveStoredPath(meta))) {
                in.transferTo(zip);
            }
            zip.closeEntry();
        }
        zip.finish();
        zip.flush();
    }

    /**
     * 条目名净化：只取 basename，去掉控制字符、非法字符与前导点，
     * 结果不含 {@code /}、{@code \}、前导 {@code .}、{@code :} 与控制字符，
     * 因此解压时不可能写到目标目录之外。
     */
    static String sanitizeEntryName(String originalName) {
        String n = (originalName == null) ? "" : originalName.replace('\\', '/');
        int slash = n.lastIndexOf('/');
        if (slash >= 0) {
            n = n.substring(slash + 1);                                 // 只取 basename
        }
        n = n.replaceAll("\\p{Cntrl}", "").replace(':', '_').trim();    // ':' 在 Windows 解压非法
        while (n.startsWith(".")) {
            n = n.substring(1);                                         // 去前导点，".." 亦被清空
        }
        return n.isEmpty() ? FALLBACK_ENTRY_NAME : n;
    }

    /**
     * 重名不覆盖：首次出现的名字原样返回，之后在扩展名前追加 (1)、(2)…
     * 比较大小写不敏感（Windows 解压时 A.txt 与 a.txt 会互相覆盖）。
     */
    static String uniqueEntryName(String name, Set<String> usedLowercase) {
        if (usedLowercase.add(name.toLowerCase(Locale.ROOT))) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String base = (dot > 0) ? name.substring(0, dot) : name;
        String ext = (dot > 0) ? name.substring(dot) : "";
        for (int i = 1; ; i++) {                                        // 每次尝试都会写入集合，循环必然终止
            String candidate = base + "(" + i + ")" + ext;
            if (usedLowercase.add(candidate.toLowerCase(Locale.ROOT))) {
                return candidate;
            }
        }
    }
}
