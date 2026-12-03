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
                var select = el('currencySelect');
                var newOption = select.querySelector('option[value="new"]');
                types.forEach(function (type) {
                    var option = document.createElement('option');
                    option.value = type.id;
                    option.textContent = type.regionName + ' - ' + type.currencyName;
                    select.insertBefore(option, newOption);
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

    function sendBatch(target, rows) {
        var headers = { 'Content-Type': 'application/json' };
        var token = readCookie('XSRF-TOKEN');
        if (token) headers['X-XSRF-TOKEN'] = token;
        return fetch('/admin/api/stores/import-region', {
            method: 'POST',
            headers: headers,
            body: JSON.stringify(Object.assign({ rows: rows }, target))
        }).then(function (res) {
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

    function addFailures(failures) {
        var tbody = el('failureTable').querySelector('tbody');
        failures.forEach(function (failure) {
            var tr = document.createElement('tr');
            [failure.merchantNo, failure.name, failure.address, failure.reason].forEach(function (value) {
                var td = document.createElement('td');
                td.textContent = value || '';
                tr.appendChild(td);
            });
            tbody.appendChild(tr);
        });
        if (failures.length) el('failureSection').hidden = false;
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
                result = await sendBatch(target, batch);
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

        el('currencySelect').addEventListener('change', function () {
            var isNew = el('currencySelect').value === 'new';
            ['newRegionName', 'newCurrencyName'].forEach(function (id) {
                el(id).hidden = !isNew;
                el(id).required = isNew;
            });
        });

        el('stopButton').addEventListener('click', function () {
            stopRequested = true;
        });

        el('regionImportForm').addEventListener('submit', function (event) {
            event.preventDefault();
            var selected = el('currencySelect').value;
            var target =
                selected === 'new'
                    ? { regionName: el('newRegionName').value, currencyName: el('newCurrencyName').value }
                    : { currencyTypeId: Number(selected) };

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
