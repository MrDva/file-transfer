package com.filetransfer.controller;

import com.filetransfer.model.FileMeta;
import com.filetransfer.service.FileService;
import com.filetransfer.util.FileSizeFormatter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.Optional;

@Controller
@RequestMapping("/share")
public class ShareController {

    private final FileService fileService;

    public ShareController(FileService fileService) {
        this.fileService = fileService;
    }

    @GetMapping("/{shareCode}")
    public String sharePage(@PathVariable String shareCode, Model model, HttpServletResponse response) {
        Optional<FileMeta> metaOpt = fileService.getFileByShareCode(shareCode);
        if (metaOpt.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return "error/404";
        }

        FileMeta meta = metaOpt.get();
        model.addAttribute("file", meta);
        model.addAttribute("formattedSize", FileSizeFormatter.format(meta.getFileSize()));
        return "share";
    }
}
