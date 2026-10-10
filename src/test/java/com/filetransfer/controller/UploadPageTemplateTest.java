package com.filetransfer.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * upload.html 文件选择器激活方式的回归测试（change: fix-ios-chrome-upload）。
 *
 * <p>背景：iOS 上所有浏览器均为 WebKit 内核。WebKit 的
 * {@code FileInputType::handleDOMActivateEvent() → showPicker() → applyFileChooserSettings()}
 * 每次激活都会无条件 {@code invalidate()} 已打开的 FileChooser（把 m_client 置空），
 * 之后 {@code FileChooser::chooseFiles()} 中 {@code if (!m_client) return;} 会静默
 * 丢弃用户选择的文件。因此一次用户点击只能产生一次文件选择器激活。</p>
 *
 * <p>旧实现中「选择文件」按钮的内联 onclick 与 #uploadArea 的 click 监听同时调用
 * {@code fileInput.click()}，一次点击触发两次激活，导致 iOS 上选择照片或文件后无法上传；
 * Chromium 的 {@code WebContentsImpl::RunFileChooser()} 以 {@code active_file_chooser_}
 * 守卫忽略第二次请求，所以桌面与 Android Chrome 表现正常。</p>
 */
@DisplayName("upload.html 文件选择器激活方式")
class UploadPageTemplateTest {

    private static final String TEMPLATE = readTemplate();

    private static String readTemplate() {
        try (var in = new ClassPathResource("templates/upload.html").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean contains(String regex) {
        return Pattern.compile(regex, Pattern.DOTALL).matcher(TEMPLATE).find();
    }

    private static String cssRule(String selector) {
        Matcher matcher = Pattern.compile(selector + "\\s*\\{([^}]*)}", Pattern.DOTALL).matcher(TEMPLATE);
        assertTrue(matcher.find(), "未找到样式规则：" + selector);
        return matcher.group(1).replaceAll("\\s+", "");
    }

    @Test
    @DisplayName("页面不应通过脚本调用 fileInput.click()")
    void shouldNotProgrammaticallyClickFileInput() {
        assertFalse(contains("fileInput\\.click\\s*\\("),
                "不应存在 fileInput.click() 编程式激活：WebKit 二次激活会丢弃用户选择的文件");
        assertFalse(contains("getElementById\\(\\s*[\"']fileInput[\"']\\s*\\)\\.click\\s*\\("),
                "不应存在 getElementById('fileInput').click() 编程式激活");
    }

    @Test
    @DisplayName("#uploadArea 不应绑定触发文件选择器的 click 监听")
    void uploadAreaShouldNotTriggerFileInput() {
        assertFalse(contains("uploadArea\\.addEventListener\\(\\s*[\"']click[\"']"),
                "#uploadArea 不应再注册 click 监听，否则会与原生激活叠加造成二次激活");
    }

    @Test
    @DisplayName("#fileInput 应作为覆盖上传区域的原生激活目标（非 display:none）")
    void fileInputShouldBeNativeActivationOverlay() {
        Matcher tagMatcher = Pattern.compile("<input[^>]*id=\"fileInput\"[^>]*>", Pattern.DOTALL).matcher(TEMPLATE);
        assertTrue(tagMatcher.find(), "未找到 <input id=\"fileInput\"> 元素");
        String inputTag = tagMatcher.group().replaceAll("\\s+", "");
        assertFalse(inputTag.contains("display:none"),
                "#fileInput 不应使用 display:none：应依赖浏览器原生点击激活而非编程式 click()");
        assertTrue(inputTag.contains("class=\"upload-input\""),
                "#fileInput 应使用 upload-input 样式类作为覆盖层");
    }

    @Test
    @DisplayName("样式应支持原生激活（relative + 覆盖层 + 按钮点击穿透）")
    void stylesShouldSupportNativeActivation() {
        String areaCss = cssRule("\\.upload-area");
        assertTrue(areaCss.contains("position:relative"),
                ".upload-area 需要 position: relative 作为覆盖层定位上下文");
        Matcher borderMatcher = Pattern.compile("border:(\\d+)px").matcher(areaCss);
        assertTrue(borderMatcher.find(), ".upload-area 应声明明确的边框宽度");

        String inputCss = cssRule("\\.upload-input");
        assertTrue(inputCss.contains("position:absolute"), ".upload-input 应绝对定位覆盖上传区域");
        // 覆盖层相对 .upload-area 的 padding box 定位，必须外扩与边框同样的宽度，
        // 才能与修改前「容器 click 监听」的命中范围一致（整个边框盒，含虚线边框环）。
        String borderWidth = borderMatcher.group(1);
        assertTrue(inputCss.contains("inset:-" + borderWidth + "px"),
                ".upload-input 应外扩 " + borderWidth + "px 以覆盖 .upload-area 的边框环（inset: -" + borderWidth + "px）");
        assertTrue(inputCss.contains("opacity:0"), ".upload-input 应透明以形成隐形点击目标");

        assertTrue(cssRule("\\.upload-cta").contains("pointer-events:none"),
                ".upload-cta 应设置 pointer-events: none 使点击穿透到覆盖层 input");
    }
}
