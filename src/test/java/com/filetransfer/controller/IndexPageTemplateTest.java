package com.filetransfer.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * index.html 批量下载的模板约束测试（change: multi-file-upload-download，设计 §4.3）。
 *
 * <p>最关键的回归红线：批量下载的 {@code <form>} 只能包住工具条控件。桌面表格与手机卡片里的
 * 「预览」「删除」按钮没有 {@code type} 属性，一旦落入表单内就会变成提交按钮，
 * 点击预览/删除会顺带提交 ids 查询串并触发一次下载。</p>
 */
@DisplayName("index.html 批量下载结构约束")
class IndexPageTemplateTest {

    private static final String TEMPLATE = readTemplate();

    private static String readTemplate() {
        try (var in = new ClassPathResource("templates/index.html").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String formBlock() {
        int start = TEMPLATE.indexOf("<form id=\"batchDownloadForm\"");
        assertTrue(start >= 0, "未找到 #batchDownloadForm");
        int end = TEMPLATE.indexOf("</form>", start);
        assertTrue(end > start, "#batchDownloadForm 未正确闭合");
        return TEMPLATE.substring(start, end);
    }

    /** 返回所有匹配标签的规范化文本（属性间空白压成单空格，便于做包含断言）。 */
    private static List<String> tags(String regex) {
        List<String> result = new ArrayList<>();
        Matcher matcher = Pattern.compile(regex, Pattern.DOTALL).matcher(TEMPLATE);
        while (matcher.find()) {
            result.add(matcher.group().replaceAll("\\s+", " "));
        }
        return result;
    }

    private static boolean containsLiteral(String literal) {
        return TEMPLATE.contains(literal);
    }

    private static int countOccurrences(String literal) {
        return TEMPLATE.split(Pattern.quote(literal), -1).length - 1;
    }

    @Test
    @DisplayName("表单只包住工具条，且不包含文件列表里的按钮")
    void formShouldWrapOnlyToolbar() {
        String form = formBlock();
        assertTrue(form.contains("action=\"/api/files/download-zip\""), "表单应提交到批量下载端点");
        assertTrue(form.contains("method=\"get\""), "批量下载必须是 GET：可用浏览器原生下载，不依赖 JS");
        assertTrue(form.contains("id=\"selectionCount\""), "工具条应包含 #selectionCount（refreshSelection 依赖它）");
        assertFalse(form.contains("preview-btn"), "表单内不得出现 .preview-btn：没有 type 属性会变成提交按钮");
        assertFalse(form.contains("delete-btn"), "表单内不得出现 .delete-btn：没有 type 属性会变成提交按钮");
        assertFalse(form.contains("th:each"), "表单不得扩展到包住文件列表（不应出现 th:each）");
    }

    @Test
    @DisplayName("行内复选框：两套布局各一处、用 form 关联、无 id")
    void rowCheckboxesShouldBeFormAssociatedWithoutId() {
        List<String> checkboxes = tags("<input[^>]*class=\"form-check-input batch-select[^\"]*\"[^>]*>");
        assertEquals(2, checkboxes.size(), "应只有两处行内复选框（手机卡片 + 桌面表格）");
        for (String tag : checkboxes) {
            assertTrue(tag.contains("form=\"batchDownloadForm\""), "行内复选框必须用 form 属性关联到工具条表单：" + tag);
            assertTrue(tag.contains("name=\"ids\""), "行内复选框必须以 ids 作为参数名：" + tag);
            assertTrue(tag.contains("th:value=\"${file.id}\""), "行内复选框的值必须是文件 id：" + tag);
            assertFalse(tag.contains("id="), "行内复选框不得带 id（两套布局各渲染一次会产生重复 id）：" + tag);
        }
    }

    @Test
    @DisplayName("全选复选框：无 name、初始未选中")
    void selectAllCheckboxShouldHaveNoName() {
        List<String> found = tags("<input[^>]*id=\"selectAllCheckbox\"[^>]*>");
        assertEquals(1, found.size(), "应只有一个全选复选框");
        String tag = found.get(0);
        assertTrue(tag.contains("type=\"checkbox\""), "全选控件应是复选框：" + tag);
        assertFalse(tag.contains("name="), "全选复选框不得带 name，否则它的值会被当作 ids 提交：" + tag);
        assertFalse(tag.contains("checked"), "全选复选框初始应未选中：" + tag);
    }

    @Test
    @DisplayName("批量下载按钮：type=submit 且初始 disabled")
    void downloadButtonShouldBeSubmitAndInitiallyDisabled() {
        List<String> buttons = tags("<button[^>]*id=\"batchDownloadBtn\"[^>]*>");
        assertEquals(1, buttons.size(), "应只有一个批量下载按钮");
        String button = buttons.get(0);
        assertTrue(button.contains("type=\"submit\""), "批量下载按钮必须是提交按钮：" + button);
        assertTrue(button.contains("disabled"), "无选择时按钮必须禁用（不发起请求）：" + button);
    }

    @Test
    @DisplayName("单文件下载链接仍保留（两套布局各一处）")
    void singleFileDownloadLinkShouldRemain() {
        assertEquals(2, countOccurrences("'/api/files/' + ${file.id}"),
                "单文件下载链接不应被批量下载取代（手机卡片 + 桌面表格各一处）");
    }

    @Test
    @DisplayName("计数按去重后的文件数，而非两套布局的复选框数")
    void selectionCountShouldCountDistinctFiles() {
        assertTrue(containsLiteral("function selectedValues()"),
                "应有 selectedValues()：两套布局同步后同一文件会有两个勾选，计数必须按 id 去重");
        assertTrue(containsLiteral("const distinctChecked = selectedValues();"),
                "refreshSelection 必须用去重后的集合计数与判定按钮可用性");
        assertTrue(containsLiteral("已选 ${distinctChecked.size} 个文件"), "计数文案应使用去重后的文件数");
    }

    @Test
    @DisplayName("脚本：可见布局判定、文档级 change 委托与提交守卫")
    void scriptShouldGuardSubmitAndDelegateChange() {
        assertTrue(containsLiteral("document.querySelectorAll('.batch-select')"),
                "脚本应通过 .batch-select 收集复选框");
        assertTrue(containsLiteral("function visibleCheckboxes()"), "应存在 visibleCheckboxes()：全选只作用于可见布局");
        assertTrue(containsLiteral("function syncCounterpart(cb)"), "应存在 syncCounterpart()：两套布局保持一致");
        assertTrue(containsLiteral("function refreshSelection()"), "应存在 refreshSelection()：计数 + 按钮可用性");
        assertTrue(containsLiteral("document.addEventListener('change'"),
                "change 必须用文档级委托：行内复选框在表单 DOM 之外，绑在表单上收不到事件");
        assertFalse(containsLiteral("batchForm.addEventListener('change'"),
                "不得把 change 绑在 <form> 上（设计 §4.2 的这处写法收不到行内复选框事件）");
        assertTrue(containsLiteral("batchForm.addEventListener('submit'"), "提交守卫应绑在表单上");
        assertTrue(containsLiteral("e.preventDefault()"), "无选择时必须阻止提交");
        assertTrue(containsLiteral("downloadBtn.disabled = true"), "提交后应临时禁用按钮，防止重复提交");
    }
}
