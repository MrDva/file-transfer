package com.filetransfer.controller;

import com.filetransfer.model.FileMeta;
import com.filetransfer.service.FileService;
import com.filetransfer.util.FileSizeFormatter;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller
public class HomeController {

    private final FileService fileService;

    public HomeController(FileService fileService) {
        this.fileService = fileService;
    }

    @GetMapping("/")
    public String home(Model model) {
        List<FileMeta> files = fileService.getPublicFiles();
        model.addAttribute("files", files);
        model.addAttribute("fileSizeFormatter", new FileSizeFormatter());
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
