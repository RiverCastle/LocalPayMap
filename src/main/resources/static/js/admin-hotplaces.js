(function () {
    'use strict';

    var API = '/admin/api/hotplaces';
    var DEFAULT_CENTER = { lat: 37.5665, lng: 126.978 }; // 서울시청
    var map = null;
    var marker = null;

    function el(id) {
        return document.getElementById(id);
    }

    function headers() {
        var result = { 'Content-Type': 'application/json' };
        var match = document.cookie.match(/(^| )XSRF-TOKEN=([^;]+)/);
        if (match) result['X-XSRF-TOKEN'] = decodeURIComponent(match[2]);
        return result;
    }

    /** 실패하면 서버가 준 message 로 Error 를 던진다. */
    function api(method, url, body) {
        var options = { method: method, headers: headers() };
        if (body !== undefined) options.body = JSON.stringify(body);
        return fetch(url, options).then(function (res) {
            if (!res.ok) {
                return res
                    .json()
                    .catch(function () {
                        return {};
                    })
                    .then(function (data) {
                        throw new Error(data.message || '요청 실패 (HTTP ' + res.status + ')');
                    });
            }
            return res.status === 204 ? null : res.json();
        });
    }

    function fail(err) {
        alert(err.message);
    }

    // ---------- 지도 ----------

    function placeMarker(lat, lng) {
        if (!map) return;
        var position = new naver.maps.LatLng(lat, lng);
        if (!marker) marker = new naver.maps.Marker({ position: position });
        marker.setPosition(position);
        marker.setMap(map);
    }

    function initMap() {
        // 지도 스크립트를 못 불러와도 위도·경도 직접 입력으로 등록할 수 있어야 한다.
        if (!window.naver || !window.naver.maps) {
            el('hotplaceMap').textContent = '지도를 불러오지 못했습니다. 위도·경도를 직접 입력해 주세요.';
            return;
        }
        map = new naver.maps.Map(el('hotplaceMap'), {
            center: new naver.maps.LatLng(DEFAULT_CENTER.lat, DEFAULT_CENTER.lng),
            zoom: 12
        });
        naver.maps.Event.addListener(map, 'click', function (event) {
            var lat = event.coord.lat();
            var lng = event.coord.lng();
            el('formLat').value = lat.toFixed(6);
            el('formLng').value = lng.toFixed(6);
            placeMarker(lat, lng);
        });
    }

    /** 숫자를 직접 고친 경우에도 마커와 지도가 따라가게 한다. */
    function syncMarkerFromInputs() {
        var lat = parseFloat(el('formLat').value);
        var lng = parseFloat(el('formLng').value);
        if (!map || !(Math.abs(lat) <= 90) || !(Math.abs(lng) <= 180)) return;
        placeMarker(lat, lng);
        map.setCenter(new naver.maps.LatLng(lat, lng));
    }

    // ---------- 폼 ----------

    function fillForm(hotplace) {
        el('formTitle').textContent = '핫플레이스 수정';
        el('hotplaceId').value = hotplace.id;
        el('formName').value = hotplace.name;
        el('formLat').value = hotplace.lat;
        el('formLng').value = hotplace.lng;
        el('formOrder').value = hotplace.displayOrder;
        el('formActive').checked = hotplace.active;
        syncMarkerFromInputs();
        window.scrollTo({ top: 0, behavior: 'smooth' });
    }

    function resetForm() {
        el('formTitle').textContent = '핫플레이스 등록';
        el('hotplaceForm').reset();
        el('hotplaceId').value = '';
        if (marker) marker.setMap(null);
    }

    function submit(event) {
        event.preventDefault();
        var id = el('hotplaceId').value;
        var payload = {
            name: el('formName').value,
            lat: Number(el('formLat').value),
            lng: Number(el('formLng').value),
            displayOrder: Number(el('formOrder').value || 0),
            active: el('formActive').checked
        };
        api(id ? 'PUT' : 'POST', id ? API + '/' + id : API, payload)
            .then(function () {
                resetForm();
                return load();
            })
            .catch(fail);
    }

    // ---------- 목록 ----------

    function button(text, onClick) {
        var b = document.createElement('button');
        b.type = 'button';
        b.textContent = text;
        b.addEventListener('click', onClick);
        return b;
    }

    function remove(hotplace) {
        if (!confirm("'" + hotplace.name + "' 핫플레이스를 삭제할까요?")) return;
        api('DELETE', API + '/' + hotplace.id)
            .then(function () {
                if (el('hotplaceId').value === String(hotplace.id)) resetForm();
                return load();
            })
            .catch(fail);
    }

    function load() {
        return api('GET', API)
            .then(function (hotplaces) {
                var tbody = el('hotplaceTable').querySelector('tbody');
                tbody.textContent = '';
                hotplaces.forEach(function (hotplace) {
                    var tr = document.createElement('tr');
                    [hotplace.displayOrder, hotplace.name, hotplace.lat, hotplace.lng, hotplace.active ? '노출' : '숨김']
                        .forEach(function (value) {
                            var td = document.createElement('td');
                            td.textContent = value;
                            tr.appendChild(td);
                        });
                    var actions = document.createElement('td');
                    actions.appendChild(button('수정', function () { fillForm(hotplace); }));
                    actions.appendChild(button('삭제', function () { remove(hotplace); }));
                    tr.appendChild(actions);
                    tbody.appendChild(tr);
                });
            })
            .catch(fail);
    }

    document.addEventListener('DOMContentLoaded', function () {
        initMap();
        el('hotplaceForm').addEventListener('submit', submit);
        el('resetButton').addEventListener('click', resetForm);
        el('formLat').addEventListener('change', syncMarkerFromInputs);
        el('formLng').addEventListener('change', syncMarkerFromInputs);
        load();
    });
})();
