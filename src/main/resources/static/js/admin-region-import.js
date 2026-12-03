(function () {
    // 좌표 변환이 건당 한 번의 외부 호출이라, 작게 나눠 보내 요청 시간 초과를 피하고 진행률을 보여준다.
    var BATCH_SIZE = 20;
    var stopRequested = false;

    function el(id) {
        return document.getElementById(id);
    }

    function readCookie(name) {
        var match = document.cookie.match(new RegExp('(^| )' + name + '=([^;]+)'));
        return match ? decodeURIComponent(match[2]) : null;
    }

    function loadCurrencyTypes() {
        fetch('/api/currency-types')
            .then(function (res) {
                return res.json();
            })
            .then(function (types) {
                document.querySelectorAll('.currency-select').forEach(function (select) {
                    var newOption = select.querySelector('option[value="new"]');
                    types.forEach(function (type) {
                        var option = document.createElement('option');
                        option.value = type.id;
                        option.textContent = type.regionName + ' - ' + type.currencyName;
                        select.insertBefore(option, newOption);
                    });
                });
            });
    }

    function extractRows(text, label) {
        var json;
        try {
            json = JSON.parse(text.replace(/^﻿/, '').trim());
        } catch (e) {
            throw new Error(label + ': JSON 형식이 올바르지 않습니다. (' + e.message + ')');
        }
        var rows = [];
        (Array.isArray(json) ? json : [json]).forEach(function (page) {
            var sections = page && page.RegionMnyFacltStus;
            if (!Array.isArray(sections)) {
                throw new Error(label + ': RegionMnyFacltStus 항목이 없습니다.');
            }
            sections.forEach(function (section) {
                if (section && Array.isArray(section.row)) rows = rows.concat(section.row);
            });
        });
        return rows;
    }

    function readRows() {
        var files = Array.from(el('jsonFiles').files);
        if (!files.length) {
            return Promise.resolve().then(function () {
                return extractRows(el('jsonText').value, '입력란');
            });
        }
        return Promise.all(
            files.map(function (file) {
                return file.text().then(function (text) {
                    return extractRows(text, file.name);
                });
            })
        ).then(function (lists) {
            return [].concat.apply([], lists);
        });
    }

    function api(url, body) {
        var headers = { 'Content-Type': 'application/json' };
        var token = readCookie('XSRF-TOKEN');
        if (token) headers['X-XSRF-TOKEN'] = token;
        var options = body === undefined ? {} : { method: 'POST', headers: headers, body: JSON.stringify(body) };
        return fetch(url, options).then(function (res) {
            return res
                .json()
                .catch(function () {
                    throw new Error('HTTP ' + res.status + ' (로그인이 만료되었다면 새로고침해 주세요)');
                })
                .then(function (body) {
                    if (!res.ok) throw new Error(body.message || 'HTTP ' + res.status);
                    return body;
                });
        });
    }

    function appendFailureRows(table, failures) {
        var tbody = table.querySelector('tbody');
        failures.forEach(function (failure) {
            var tr = document.createElement('tr');
            [failure.merchantNo, failure.name, failure.address, failure.reason].forEach(function (value) {
                var td = document.createElement('td');
                td.textContent = value || '';
                tr.appendChild(td);
            });
            tbody.appendChild(tr);
        });
    }

    function addFailures(failures) {
        appendFailureRows(el('failureTable'), failures);
        if (failures.length) el('failureSection').hidden = false;
    }

    function bindCurrencySelect(selectId, regionId, currencyId) {
        el(selectId).addEventListener('change', function () {
            var isNew = el(selectId).value === 'new';
            [regionId, currencyId].forEach(function (id) {
                el(id).hidden = !isNew;
                el(id).required = isNew;
            });
        });
    }

    function currencyTarget(selectId, regionId, currencyId) {
        var selected = el(selectId).value;
        return selected === 'new'
            ? { regionName: el(regionId).value, currencyName: el(currencyId).value }
            : { currencyTypeId: Number(selected) };
    }

    var AUTO_URL = '/admin/api/stores/import-gyeonggi';
    var STATE_LABELS = { RUNNING: '실행 중', COMPLETED: '완료', STOPPED: '중단됨', FAILED: '실패' };
    var pollTimer = null;

    function renderAutoStatus(status) {
        var running = status.state === 'RUNNING';
        el('autoStartButton').disabled = running;
        el('autoStopButton').hidden = !running;
        if (status.state === 'IDLE') return;

        el('autoProgress').hidden = !status.totalCount;
        el('autoProgress').max = status.totalPages || 1;
        // 이어서 실행한 경우에도 맞도록, 끝낸 페이지 수에 현재 페이지의 진행분을 더한다.
        el('autoProgress').value = status.nextPage - 1 + (running ? (status.processed % 1000) / 1000 : 0);

        var text = '[' + STATE_LABELS[status.state] + '] ' + status.sigunName;
        if (status.totalPages) {
            text +=
                ' - 전체 ' + status.totalCount + '건, ' +
                Math.min(status.nextPage, status.totalPages) + ' / ' + status.totalPages + ' 페이지';
        }
        text +=
            ' - 이번 실행 ' + status.processed + '건 처리: 신규 ' + status.inserted + ', 수정 ' + status.updated +
            ', 삭제 ' + status.removed + ', 제외 ' + status.skipped + ', 실패 ' + status.failureCount;
        if (status.failureCount > status.failures.length) {
            text += ' (표에는 처음 ' + status.failures.length + '건만 표시)';
        }
        if (status.message) text += '. ' + status.message;
        el('autoStatus').textContent = text;

        el('autoFailureTable').querySelector('tbody').innerHTML = '';
        appendFailureRows(el('autoFailureTable'), status.failures);
        el('autoFailureTable').hidden = !status.failures.length;

        if (status.state === 'STOPPED' || status.state === 'FAILED') {
            el('autoStartPage').value = status.nextPage;
            el('autoSigunName').value = status.sigunName;
        }
    }

    function pollAutoStatus() {
        clearTimeout(pollTimer);
        api(AUTO_URL)
            .then(function (status) {
                renderAutoStatus(status);
                if (status.state === 'RUNNING') pollTimer = setTimeout(pollAutoStatus, 2000);
            })
            .catch(function (err) {
                el('autoStatus').textContent = '상태를 확인하지 못했습니다. ' + err.message;
                pollTimer = setTimeout(pollAutoStatus, 10000);
            });
    }

    function initAutoImport() {
        bindCurrencySelect('autoCurrencySelect', 'autoRegionName', 'autoCurrencyName');
        el('autoImportForm').addEventListener('submit', function (event) {
            event.preventDefault();
            var body = currencyTarget('autoCurrencySelect', 'autoRegionName', 'autoCurrencyName');
            body.sigunName = el('autoSigunName').value;
            body.startPage = Number(el('autoStartPage').value);
            el('autoStartButton').disabled = true;
            api(AUTO_URL, body)
                .then(pollAutoStatus)
                .catch(function (err) {
                    el('autoStartButton').disabled = false;
                    el('autoStatus').textContent = err.message;
                });
        });
        el('autoStopButton').addEventListener('click', function () {
            api(AUTO_URL + '/stop', {}).then(pollAutoStatus);
        });
        // 페이지를 다시 열었을 때 실행 중인 작업이나 마지막 결과를 보여준다.
        pollAutoStatus();
    }

    async function runImport(target) {
        var rows = await readRows();
        if (!rows.length) throw new Error('가져올 가맹점(row)이 없습니다.');

        var total = { done: 0, inserted: 0, updated: 0, removed: 0, skipped: 0, failed: 0 };
        function summary() {
            return (
                total.done + ' / ' + rows.length + '건 처리 - 신규 ' + total.inserted + ', 수정 ' + total.updated +
                ', 삭제 ' + total.removed + ', 제외 ' + total.skipped + ', 실패 ' + total.failed
            );
        }

        el('progress').max = rows.length;
        el('progress').value = 0;
        el('progress').hidden = false;
        el('stopButton').hidden = false;
        el('importStatus').textContent = summary();

        while (total.done < rows.length && !stopRequested) {
            var batch = rows.slice(total.done, total.done + BATCH_SIZE);
            var result;
            try {
                result = await api('/admin/api/stores/import-region', Object.assign({ rows: batch }, target));
            } catch (e) {
                throw new Error('중단됨 (' + summary() + '). ' + e.message);
            }
            total.done += batch.length;
            ['inserted', 'updated', 'removed', 'skipped'].forEach(function (key) {
                total[key] += result[key];
            });
            total.failed += result.failures.length;
            addFailures(result.failures);
            el('progress').value = total.done;
            el('importStatus').textContent = summary();
        }
        el('importStatus').textContent = (stopRequested ? '중단됨: ' : '완료: ') + summary();
    }

    document.addEventListener('DOMContentLoaded', function () {
        loadCurrencyTypes();
        initAutoImport();
        bindCurrencySelect('currencySelect', 'newRegionName', 'newCurrencyName');

        el('stopButton').addEventListener('click', function () {
            stopRequested = true;
        });

        el('regionImportForm').addEventListener('submit', function (event) {
            event.preventDefault();
            var target = currencyTarget('currencySelect', 'newRegionName', 'newCurrencyName');

            stopRequested = false;
            el('startButton').disabled = true;
            el('failureSection').hidden = true;
            el('progress').hidden = true;
            el('failureTable').querySelector('tbody').innerHTML = '';
            el('importStatus').textContent = '읽는 중...';

            runImport(target)
                .catch(function (err) {
                    el('importStatus').textContent = err.message;
                })
                .finally(function () {
                    el('startButton').disabled = false;
                    el('stopButton').hidden = true;
                });
        });
    });
})();
