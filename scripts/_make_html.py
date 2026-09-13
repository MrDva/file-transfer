# -*- coding: utf-8 -*-
"""Write bluetooth.html. The HTML lives in a single triple-quoted string.
All non-ASCII chars use \\uXXXX or \\UXXXXXXXX escapes to stay ASCII source.
"""
import os

OUT = r"D:\project\file-transfer\src\main\resources\templates\bluetooth.html"

HTML = """<!DOCTYPE html>
<html xmlns:th="http://www.thymeleaf.org" lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>\u84dd\u7259\u4f20\u8f93 - \u5c40\u57df\u7f51\u6587\u4ef6\u4f20\u8f93</title>
    <link href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css" rel="stylesheet">
    <style>
        .device-card { transition: all 0.2s; }
        .device-card:hover { background-color: #f8f9fa; }
        .status-badge { font-size: 0.8rem; }
        .scanning-spinner { display: none; }
        .scanning.active .scanning-spinner { display: inline-block; }
        .progress-bt { height: 20px; display: none; }
        .progress-bt.active { display: flex; }
        .source-badge { font-size: 0.75rem; }
        .platform-badge { font-size: 0.75rem; }
        @media (max-width: 768px) {
            .device-card { padding: 8px; }
            .status-badge { font-size: 0.7rem; }
        }
    </style>
</head>
<body>
    <div class="container py-4">
        <header class="pb-3 mb-4 border-bottom">
            <div class="d-flex align-items-center justify-content-between">
                <div>
                    <h1 class="display-6">\U0001f4f6 \u84dd\u7259\u4f20\u8f93</h1>
                    <p class="text-muted mb-0">\u901a\u8fc7\u84dd\u7259\u53d1\u73b0\u9644\u8fd1\u8bbe\u5907\u3001\u53d1\u9001\u548c\u63a5\u6536\u6587\u4ef6</p>
                </div>
                <div>
                    <a href="/" class="btn btn-outline-secondary me-2">\U0001f3e0 \u9996\u9875</a>
                </div>
            </div>
        </header>

        <!-- \u5e73\u53f0\u6807\u8bc6\u5fbd\u7ae0 -->
        <div class="mb-3">
            <span class="badge bg-secondary platform-badge me-2">
                \U0001f5a5\ufe0f \u5f53\u524d\u5e73\u53f0: <strong th:text="${platform}">linux</strong>
            </span>
        </div>

        <!-- \u84dd\u7259\u72b6\u6001 -->
        <div class="alert" th:classappend="${adapterAvailable} ? 'alert-success' : 'alert-warning'">
            <strong th:if="${adapterAvailable}">\u2705 \u84dd\u7259\u9002\u914d\u5668\u53ef\u7528</strong>
            <strong th:unless="${adapterAvailable}">
                \u26a0\ufe0f \u84dd\u7259\u9002\u914d\u5668\u4e0d\u53ef\u7528
                <span th:if="${platform == 'linux' and !bluetoothctlAvailable}" class="d-block mt-1 small">
                    \u672a\u68c0\u6d4b\u5230 bluetoothctl \u5de5\u5177\uff0c\u8bf7\u786e\u4fdd\u5df2\u5b89\u88c5 BlueZ \u84dd\u7259\u534f\u8bae\u6808
                </span>
                <span th:if="${platform == 'linux' and bluetoothctlAvailable and !adapterAvailable}" class="d-block mt-1 small">
                    \u672a\u68c0\u6d4b\u5230\u84dd\u7259\u9002\u914d\u5668\uff0c\u8bf7\u786e\u4fdd\u84dd\u7259\u5df2\u5f00\u542f
                </span>
                <span th:if="${platform == 'windows' and !adapterAvailable}" class="d-block mt-1 small">
                    \u672a\u68c0\u6d4b\u5230 Windows \u84dd\u7259\u9002\u914d\u5668\u3002\u8bf7\u786e\u8ba4\uff1a
                    <ul class="mb-1 mt-1 small">
                        <li>\u672c\u673a\u5df2\u542f\u7528\u84dd\u7259\uff08\u8bbe\u7f6e \u2192 \u84dd\u7259\u548c\u8bbe\u5907\uff09</li>
                        <li>\u84dd\u7259\u9a71\u52a8\u5df2\u6b63\u786e\u5b89\u88c5\uff08\u8bbe\u5907\u7ba1\u7406\u5668\u4e2d\u65e0\u9ec4\u8272\u611f\u53f9\u53f7\uff09</li>
                    </ul>
                </span>
                <span th:if="${platform == 'windows' and bluetoothUnavailableReason != null and bluetoothUnavailableReason != ''}" class="d-block mt-1 small">
                    \u539f\u56e0: <span th:text="${bluetoothUnavailableReason}">reason</span>
                </span>
                <span th:if="${platform == 'macos'}" class="d-block mt-1 small">
                    macOS \u4e0a\u84dd\u7259\u6587\u4ef6\u4f20\u8f93\u6682\u4e0d\u652f\u6301\uff0c\u8bf7\u4f7f\u7528\u300c\u5c40\u57df\u7f51 WiFi \u4f20\u8f93\u300d\u3002
                </span>
            </strong>
HTML += """
        <div th:if="${bluetoothEnabled and adapterAvailable and platform != 'macos'}">
            <!-- \u8bbe\u5907\u626b\u63cf -->
            <div class="card mb-4">
                <div class="card-header d-flex justify-content-between align-items-center">
                    <h5 class="mb-0">\U0001f50d \u9644\u8fd1\u8bbe\u5907</h5>
                    <button class="btn btn-primary btn-sm" id="scanBtn" onclick="startScan()">
                        <span class="scanning-spinner spinner-border spinner-border-sm me-1"></span>
                        \U0001f504 \u626b\u63cf\u8bbe\u5907
                    </button>
                </div>
                <div class="card-body">
                    <div id="scanResults">
                        <div th:if="${#lists.isEmpty(pairedDevices)}" class="text-center py-3 text-muted">
                            <p th:if="${platform == 'linux'}">\u6682\u65e0\u5df2\u914d\u5bf9\u8bbe\u5907\uff0c\u70b9\u51fb\"\u626b\u63cf\u8bbe\u5907\"\u53d1\u73b0\u9644\u8fd1\u84dd\u7259\u8bbe\u5907</p>
                            <p th:if="${platform == 'windows'}">\u6682\u65e0\u5df2\u914d\u5bf9\u8bbe\u5907\u3002\u8bf7\u5728 Windows\u300c\u8bbe\u7f6e \u2192 \u84dd\u7259\u548c\u8bbe\u5907\u300d\u4e2d\u5148\u4e0e\u76ee\u6807\u8bbe\u5907\u914d\u5bf9\u3002</p>
                        </div>
                        <div th:unless="${#lists.isEmpty(pairedDevices)}">
                            <h6 class="text-muted mb-2">\u5df2\u914d\u5bf9\u8bbe\u5907</h6>
                            <div class="list-group mb-3" id="pairedDevicesList">
                                <div th:each="device : ${pairedDevices}"
                                     class="list-group-item list-group-item-action device-card d-flex justify-content-between align-items-center">
                                    <div>
                                        <strong th:text="${device.name}">Device Name</strong>
                                        <br>
                                        <small class="text-muted" th:text="${device.macAddress}">AA:BB:CC:DD:EE:FF</small>
                                    </div>
                                    <span class="badge bg-success status-badge">\u5df2\u914d\u5bf9</span>
                                </div>
                            </div>
                        </div>
                    </div>
                </div>
            </div>
"""
HTML += """
            <!-- \u6587\u4ef6\u53d1\u9001 -->
            <div class="card mb-4">
                <div class="card-header">
                    <h5 class="mb-0">\U0001f4e4 \u53d1\u9001\u6587\u4ef6\u5230\u84dd\u7259\u8bbe\u5907</h5>
                </div>
                <div class="card-body">
                    <div class="row g-3">
                        <div class="col-md-5 col-12">
                            <label class="form-label">\u9009\u62e9\u6587\u4ef6</label>
                            <select class="form-select" id="fileSelect">
                                <option value="">-- \u9009\u62e9\u8981\u53d1\u9001\u7684\u6587\u4ef6 --</option>
                                <option th:each="file : ${allFiles}"
                                        th:value="${file.id}"
                                        th:text="${file.originalName} + ' (' + ${#numbers.formatDecimal(file.fileSize / 1024.0, 0, 'COMMA', 1, 'POINT')} + ' KB)'">
                                </option>
                            </select>
                        </div>
                        <div class="col-md-5 col-12">
                            <label class="form-label">\u76ee\u6807\u8bbe\u5907</label>
                            <select class="form-select" id="deviceSelect">
                                <option value="">-- \u9009\u62e9\u76ee\u6807\u84dd\u7259\u8bbe\u5907 --</option>
                                <option th:each="device : ${pairedDevices}"
                                        th:value="${device.macAddress}"
                                        th:text="${device.name} + ' (' + ${device.macAddress} + ')'">
                                </option>
                            </select>
                        </div>
                        <div class="col-md-2 col-12 d-flex align-items-end">
                            <button class="btn btn-primary w-100" onclick="sendFile()">\U0001f4e4 \u53d1\u9001</button>
                        </div>
                    </div>
                    <div class="mt-3">
                        <div class="progress progress-bt" id="sendProgress">
                            <div class="progress-bar progress-bar-striped progress-bar-animated"
                                 id="sendProgressBar" role="progressbar" style="width: 0%">0%</div>
                        </div>
                        <div id="sendStatus" class="mt-2"></div>
                    </div>
HTML += """
            <!-- \u63a5\u6536\u7684\u6587\u4ef6 -->
            <div class="card">
                <div class="card-header d-flex justify-content-between align-items-center">
                    <h5 class="mb-0">\U0001f4e5 \u84dd\u7259\u63a5\u6536\u7684\u6587\u4ef6</h5>
                    <span class="badge bg-secondary" th:text="${#lists.size(bluetoothFiles)} + ' \u4e2a\u6587\u4ef6'">0 \u4e2a\u6587\u4ef6</span>
                </div>
                <div class="card-body">
                    <div th:if="${#lists.isEmpty(bluetoothFiles)}" class="text-center py-4 text-muted">
                        <p style="font-size: 2rem;">\U0001f4ed</p>
                        <p>\u6682\u65e0\u901a\u8fc7\u84dd\u7259\u63a5\u6536\u7684\u6587\u4ef6</p>
                        <small th:if="${platform == 'linux'}">\u4ece\u5176\u4ed6\u84dd\u7259\u8bbe\u5907\u53d1\u9001\u6587\u4ef6\u5230\u6b64\u7535\u8111\uff0c\u6587\u4ef6\u5c06\u81ea\u52a8\u51fa\u73b0\u5728\u8fd9\u91cc</small>
                        <small th:if="${platform == 'windows'}">\u901a\u8fc7 Windows \u84dd\u7259\u63a5\u6536\u7684\u6587\u4ef6\u5c06\u81ea\u52a8\u51fa\u73b0\u5728\u8fd9\u91cc\uff08\u63a5\u6536\u76ee\u5f55: <code>%USERPROFILE%\.file-transfer\bluetooth-received</code>\uff09</small>
                    </div>
                    <div th:unless="${#lists.isEmpty(bluetoothFiles)}">
                        <div class="table-responsive">
                            <table class="table table-hover">
                                <thead>
                                    <tr>
                                        <th>\u6587\u4ef6\u540d</th>
                                        <th>\u5927\u5c0f</th>
                                        <th>\u6765\u6e90</th>
                                        <th>\u63a5\u6536\u65f6\u95f4</th>
                                        <th>\u64cd\u4f5c</th>
                                    </tr>
                                </thead>
                                <tbody>
                                    <tr th:each="file : ${bluetoothFiles}">
                                        <td>
                                            <span>\U0001f4c4</span>
                                            <span th:text="${file.originalName}">filename</span>
                                        </td>
                                        <td th:text="${#numbers.formatDecimal(file.fileSize, 0, 'COMMA', 1, 'POINT')} + ' B'">1.5 MB</td>
                                        <td><span class="badge bg-info source-badge">\U0001f4f6 \u84dd\u7259</span></td>
                                        <td th:text="${#temporals.format(file.createdAt, 'yyyy-MM-dd HH:mm')}">2024-01-01 12:00</td>
                                        <td>
                                            <a th:href="@{'/api/files/' + ${file.id}}" class="btn btn-sm btn-success me-1">\U0001f4e5 \u4e0b\u8f7d</a>
                                            <button class="btn btn-sm btn-outline-danger delete-btn"
                                                    th:data-id="${file.id}"
                                                    th:data-name="${file.originalName}">\U0001f5d1\ufe0f \u5220\u9664</button>
                                        </td>
                                    </tr>
                                </tbody>
                            </table>
                        </div>
                    </div>
                </div>
            </div>
        </div>
HTML += """
    <script src="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/js/bootstrap.bundle.min.js"></script>
    <script>
        let currentTaskId = null;
        let pollInterval = null;

        async function startScan() {
            const scanBtn = document.getElementById('scanBtn');
            const scanResults = document.getElementById('scanResults');
            scanBtn.classList.add('scanning');
            scanBtn.disabled = true;
            scanResults.innerHTML = '<div class="text-center py-3"><div class="spinner-border text-primary"></div><p class="mt-2 text-muted">\u6b63\u5728\u626b\u63cf...</p></div>';
            try {
                const response = await fetch('/api/bluetooth/scan');
                const data = await response.json();
                if (!data.success) {
                    scanResults.innerHTML = '<div class="alert alert-warning">' + (data.message || '\u626b\u63cf\u5931\u8d25') + '</div>';
                    return;
                }
                const devices = data.devices || [];
                if (devices.length === 0) {
                    scanResults.innerHTML = '<div class="text-center py-3 text-muted"><p>\u672a\u53d1\u73b0\u8bbe\u5907</p></div>';
                    return;
                }
                let html = '<div class="list-group">';
                devices.forEach(device => {
                    html += '<div class="list-group-item device-card d-flex justify-content-between align-items-center">' +
                            '<div><strong>' + device.name + '</strong><br>' +
                            '<small class="text-muted">' + device.macAddress + '</small></div>' +
                            '<span class="badge bg-secondary status-badge">\u5df2\u53d1\u73b0</span></div>';
                });
                html += '</div>';
                scanResults.innerHTML = html;
            } catch (err) {
                scanResults.innerHTML = '<div class="alert alert-danger">\u626b\u63cf\u8bf7\u6c42\u5931\u8d25: ' + err.message + '</div>';
            } finally {
                scanBtn.classList.remove('scanning');
                scanBtn.disabled = false;
            }
        }

        async function sendFile() {
            const fileId = document.getElementById('fileSelect').value;
            const macAddress = document.getElementById('deviceSelect').value;
            if (!fileId) { alert('\u8bf7\u9009\u62e9\u6587\u4ef6'); return; }
            if (!macAddress) { alert('\u8bf7\u9009\u62e9\u76ee\u6807\u8bbe\u5907'); return; }
            const progress = document.getElementById('sendProgress');
            const progressBar = document.getElementById('sendProgressBar');
            const sendStatus = document.getElementById('sendStatus');
            progress.classList.add('active');
            progressBar.style.width = '0%';
HTML += """
        async function pollStatus(taskId) {
            const progress = document.getElementById('sendProgress');
            const progressBar = document.getElementById('sendProgressBar');
            const sendStatus = document.getElementById('sendStatus');
            try {
                const response = await fetch('/api/bluetooth/status/' + taskId);
                if (response.status === 404) {
                    clearInterval(pollInterval);
                    progress.classList.remove('active');
                    sendStatus.innerHTML = '<div class="alert alert-warning py-2">\u26a0\ufe0f \u4efb\u52a1\u4e0d\u5b58\u5728</div>';
                    return;
                }
                const data = await response.json();
                if (data.status === 'done') {
                    clearInterval(pollInterval);
                    progressBar.style.width = '100%';
                    progressBar.textContent = '100%';
                    sendStatus.innerHTML = '<div class="alert alert-success py-2">\u2705 \u53d1\u9001\u6210\u529f\uff01</div>';
                    setTimeout(() => progress.classList.remove('active'), 2000);
                } else if (data.status === 'error') {
                    clearInterval(pollInterval);
                    progress.classList.remove('active');
                    let errorMsg = data.errorMessage || '\u672a\u77e5\u9519\u8bef';
                    let suggestion = '';
                    if (errorMsg.includes('OBEX') || errorMsg.includes('\u84dd\u7259')) {
                        suggestion = '<div class="mt-2"><a href="/" class="btn btn-sm btn-outline-primary">\U0001f3e0 \u4f7f\u7528 WiFi \u4f20\u8f93</a></div>';
                    }
                    sendStatus.innerHTML = '<div class="alert alert-danger py-2">\u274c \u53d1\u9001\u5931\u8d25: ' + errorMsg + '</div>' + suggestion;
                } else if (data.status === 'cancelled') {
                    clearInterval(pollInterval);
                    progress.classList.remove('active');
                    sendStatus.innerHTML = '<div class="alert alert-warning py-2">\u26a0\ufe0f \u5df2\u53d6\u6d88</div>';
                } else if (data.status === 'transferring') {
                    progressBar.style.width = data.progress + '%';
                    progressBar.textContent = data.progress + '%';
                }
            } catch (err) {
                clearInterval(pollInterval);
                progress.classList.remove('active');
            }
        }

        document.addEventListener('click', async function(e) {
            if (e.target.classList.contains('delete-btn')) {
                const id = e.target.getAttribute('data-id');
                const name = e.target.getAttribute('data-name');
                if (!confirm('\u786e\u5b9a\u5220\u9664\u6587\u4ef6 ' + name + ' \u5417\uff1f')) return;
                try {
                    const resp = await fetch('/api/files/' + id, { method: 'DELETE' });
                    if (resp.ok) location.reload();
                    else alert('\u5220\u9664\u5931\u8d25');
                } catch (err) {
                    alert('\u5220\u9664\u5931\u8d25: ' + err.message);
                }
            }
        });
    </script>
</body>
</html>
"""

os.makedirs(os.path.dirname(OUT), exist_ok=True)
with open(OUT, 'w', encoding='utf-8') as f:
    f.write(HTML)
print('Written', OUT, 'size=', os.path.getsize(OUT))

            progressBar.textContent = '0%';
            sendStatus.innerHTML = '<div class="alert alert-info py-2">\u23f3 \u6b63\u5728\u51c6\u5907\u53d1\u9001...</div>';
            try {
                const formData = new FormData();
                formData.append('fileId', fileId);
                formData.append('macAddress', macAddress);
                const response = await fetch('/api/bluetooth/send', { method: 'POST', body: formData });
                const data = await response.json();
                if (!data.success) {
                    progress.classList.remove('active');
                    sendStatus.innerHTML = '<div class="alert alert-danger py-2">\u274c \u542f\u52a8\u53d1\u9001\u5931\u8d25: ' + (data.message || '\u672a\u77e5\u9519\u8bef') + '</div>';
                    return;
                }
                currentTaskId = data.taskId;
                sendStatus.innerHTML = '<div class="alert alert-info py-2">\U0001f4e4 \u4efb\u52a1\u5df2\u521b\u5efa (ID: ' + currentTaskId + ')\uff0c\u7b49\u5f85\u6267\u884c...</div>';
                pollInterval = setInterval(() => pollStatus(currentTaskId), 1000);
            } catch (err) {
                progress.classList.remove('active');
                sendStatus.innerHTML = '<div class="alert alert-danger py-2">\u274c \u8bf7\u6c42\u5931\u8d25: ' + err.message + '</div>';
            }
        }
"""


        <footer class="mt-4 text-center text-muted">
            <small>Powered by Spring Boot + Thymeleaf</small>
        </footer>
    </div>
"""

                    <div th:if="${platform == 'windows'}" class="alert alert-info mt-3 mb-0 small">
                        \U0001f4a1 <strong>Windows \u63d0\u793a\uff1a</strong>\u53d1\u9001\u65f6\u4f1a\u5f39\u51fa\u7cfb\u7edf Shell \u63a5\u6536\u5bf9\u8bdd\u6846\uff0c\u63a5\u6536\u65b9\u9700\u70b9\u51fb"\u63a5\u53d7"\u624d\u80fd\u5b8c\u6210\u4f20\u8f93\u3002
                    </div>
                </div>
            </div>
"""


        </div>

        <div th:unless="${bluetoothEnabled}" class="alert alert-info">
            \U0001f4ac \u84dd\u7259\u529f\u80fd\u5df2\u7981\u7528\uff08bluetooth.enabled=false\uff09
        </div>

        <!-- macOS \u5e73\u53f0\uff1a\u63d0\u793a\u7528\u6237\u6539\u7528 WiFi -->
        <div th:if="${bluetoothEnabled and platform == 'macos'}" class="alert alert-secondary">
            \U0001f34e <strong>macOS \u5e73\u53f0\u8bf4\u660e\uff1a</strong>\u7531\u4e8e macOS \u6ca1\u6709\u516c\u5f00\u7684\u84dd\u7259\u6587\u4ef6\u4f20\u8f93 API\uff0c\u672c\u7cfb\u7edf\u6682\u4e0d\u652f\u6301\u5728\u8be5\u5e73\u53f0\u4e0a\u53d1\u9001\u6216\u63a5\u6536\u84dd\u7259\u6587\u4ef6\u3002
            \u8bf7\u4f7f\u7528 <a href="/" class="alert-link">\u5c40\u57df\u7f51 WiFi \u4f20\u8f93</a> \u5b8c\u6210\u8de8\u8bbe\u5907\u6587\u4ef6\u5171\u4eab\u3002
        </div>
"""

HTML = ""  # assigned by heredoc below
