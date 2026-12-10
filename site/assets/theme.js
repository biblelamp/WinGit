// Light or dark theme of the site. Until a visitor picks one, the site follows the system
// (prefers-color-scheme); the sun/moon button in the header (#theme, hidden without JavaScript)
// switches between them and remembers the choice in localStorage. Loaded in <head> so the
// theme is set before the page is painted.
(function () {
  var KEY = 'wingit-theme';
  var root = document.documentElement;
  var media = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;

  function stored() {
    try {
      var value = window.localStorage.getItem(KEY);
      return value === 'light' || value === 'dark' ? value : null;
    } catch (e) {
      return null;
    }
  }

  function current() {
    return stored() || (media && media.matches ? 'dark' : 'light');
  }

  function apply(theme) {
    root.setAttribute('data-theme', theme);
    var button = document.getElementById('theme');
    if (button) {
      button.setAttribute('aria-pressed', theme === 'dark' ? 'true' : 'false');
    }
  }

  apply(current());

  if (media) {
    var follow = function () {
      if (!stored()) {
        apply(current());
      }
    };
    if (media.addEventListener) {
      media.addEventListener('change', follow);
    } else if (media.addListener) {
      media.addListener(follow);
    }
  }

  document.addEventListener('DOMContentLoaded', function () {
    var button = document.getElementById('theme');
    if (!button) {
      return;
    }
    apply(current());
    button.hidden = false;
    button.addEventListener('click', function () {
      var next = current() === 'dark' ? 'light' : 'dark';
      try {
        window.localStorage.setItem(KEY, next);
      } catch (e) {
        // private mode or storage off: switch for this page only
      }
      apply(next);
    });
  });
})();
