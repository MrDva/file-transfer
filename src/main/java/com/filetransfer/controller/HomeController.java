package com.filetransfer.controller;

import com.filetransfer.model.FileMeta;
import com.filetransfer.service.FileService;
import com.filetransfer.util.FileSizeFormatter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller
public class HomeController {

    private final FileService fileService;
    private final int batchDownloadMaxFiles;

    public HomeController(FileService fileService,
                          @Value("${file.batch-download.max-files:200}") int batchDownloadMaxFiles) {
        this.fileService = fileService;
        this.batchDownloadMaxFiles = batchDownloadMaxFiles;
    }

    @GetMapping("/")
    public String home(Model model) {
        List<FileMeta> files = fileService.getPublicFiles();
        model.addAttribute("files", files);
        model.addAttribute("fileSizeFormatter", new FileSizeFormatter());
        model.addAttribute("maxFiles", batchDownloadMaxFiles);   // 首页只用于文案提示
        return "index";
    }

    @GetMapping("/upload")
    public String uploadPage() {
        return "upload";
    }

    @GetMapping("/chat")
    public String chatPage() {
        return "chat";
    }
}
