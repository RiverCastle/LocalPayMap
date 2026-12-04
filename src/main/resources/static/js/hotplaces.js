(function () {
    'use strict';

    // 핫플레이스 목록 패널. 지도 쪽(map.js)과는 'hotplace:selected' 이벤트로만 연결한다.

    function el(id) {
        return document.getElementById(id);
    }

    function setOpen(open) {
        el('hotplacePanel').classList.toggle('hidden', !open);
        el('hotplaceButton').setAttribute('aria-expanded', String(open));
    }

    function render(hotplaces) {
        var list = el('hotplaceList');
        list.textContent = '';
        hotplaces.forEach(function (hotplace) {
            var item = document.createElement('button');
            item.type = 'button';
            item.className = 'hotplace-item';
            item.textContent = hotplace.name;
            item.addEventListener('click', function () {
                setOpen(false);
                document.dispatchEvent(new CustomEvent('hotplace:selected', { detail: hotplace }));
            });
            var li = document.createElement('li');
            li.appendChild(item);
            list.appendChild(li);
        });
        // 등록된 핫플레이스가 없으면 버튼 자체를 보이지 않는다.
        var button = el('hotplaceButton');
        button.hidden = hotplaces.length === 0;
        button.parentElement.classList.toggle('has-hotplaces', hotplaces.length > 0);
    }

    function init() {
        el('hotplaceButton').addEventListener('click', function () {
            var open = el('hotplacePanel').classList.contains('hidden');
            if (open) el('favoritePanel').classList.add('hidden');
            setOpen(open);
        });
        el('closeHotplacePanel').addEventListener('click', function () {
            setOpen(false);
        });
        el('favoritePanelButton').addEventListener('click', function () {
            setOpen(false);
        });

        fetch('/api/hotplaces')
            .then(function (res) {
                if (!res.ok) throw new Error('HTTP ' + res.status);
                return res.json();
            })
            .then(render)
            .catch(function (err) {
                console.error('핫플레이스 조회 실패', err);
            });
    }

    document.addEventListener('DOMContentLoaded', init);
})();
