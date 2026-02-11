/**
 * Quiz Engine
 * Loads questions for a module, presents them one at a time,
 * tracks user answers, and stores results for the results page.
 */
(function () {
  'use strict';

  // --- Parse module ID from URL ---
  var params = new URLSearchParams(window.location.search);
  var moduleId = parseInt(params.get('module'), 10);

  if (!moduleId) {
    window.location.href = 'index.html';
    return;
  }

  // --- DOM references ---
  var titleEl = document.getElementById('quizTitle');
  var progressText = document.getElementById('progressText');
  var progressFill = document.getElementById('progressFill');
  var questionNumber = document.getElementById('questionNumber');
  var questionWeight = document.getElementById('questionWeight');
  var questionText = document.getElementById('questionText');
  var optionsList = document.getElementById('optionsList');
  var prevBtn = document.getElementById('prevBtn');
  var nextBtn = document.getElementById('nextBtn');
  var submitBtn = document.getElementById('submitBtn');
  var cardEl = document.getElementById('questionCard');

  // --- State ---
  var questions = [];
  var moduleData = null;
  var currentIndex = 0;
  var answers = {}; // { questionId: selectedShuffledIndex }
  var shuffledOptions = {}; // { questionId: [{ text, originalIndex }] }

  // --- Shuffle helper (Fisher-Yates) ---
  function shuffle(arr) {
    var a = arr.slice();
    for (var i = a.length - 1; i > 0; i--) {
      var j = Math.floor(Math.random() * (i + 1));
      var tmp = a[i]; a[i] = a[j]; a[j] = tmp;
    }
    return a;
  }

  // --- Load data ---
  fetch('data/questions.json')
    .then(function (res) { return res.json(); })
    .then(function (data) {
      moduleData = data.modules.find(function (m) { return m.id === moduleId; });
      if (!moduleData) {
        window.location.href = 'index.html';
        return;
      }
      questions = moduleData.questions;

      // Pre-shuffle options for each question (once, so navigation is stable)
      questions.forEach(function (q) {
        var indexed = q.options.map(function (text, i) {
          return { text: text, originalIndex: i };
        });
        shuffledOptions[q.id] = shuffle(indexed);
      });

      titleEl.textContent = moduleData.icon + ' ' + moduleData.title;
      document.title = moduleData.title + ' — Assessment';
      render();
    })
    .catch(function () {
      cardEl.innerHTML = '<p style="color:var(--danger);">Failed to load questions.</p>';
    });

  // --- Render current question ---
  function render() {
    var q = questions[currentIndex];
    var total = questions.length;

    // Progress
    progressText.textContent = (currentIndex + 1) + ' / ' + total;
    progressFill.style.width = ((currentIndex + 1) / total * 100) + '%';

    // Question info
    questionNumber.textContent = 'Question ' + (currentIndex + 1);
    questionWeight.textContent = q.weight + ' points';
    questionText.textContent = q.question;

    // Options (shuffled)
    var opts = shuffledOptions[q.id];
    optionsList.innerHTML = '';
    opts.forEach(function (opt, i) {
      var li = document.createElement('li');
      li.className = 'option' + (answers[q.id] === i ? ' option--selected' : '');
      li.innerHTML =
        '<span class="option__radio"></span>' +
        '<span class="option__text">' + escapeHtml(opt.text) + '</span>';
      li.addEventListener('click', function () {
        answers[q.id] = i;
        render();
      });
      optionsList.appendChild(li);
    });

    // Navigation buttons
    prevBtn.disabled = currentIndex === 0;
    if (currentIndex === total - 1) {
      nextBtn.style.display = 'none';
      submitBtn.style.display = '';
    } else {
      nextBtn.style.display = '';
      submitBtn.style.display = 'none';
    }

    // Fade in
    cardEl.classList.remove('fade-in');
    void cardEl.offsetWidth; // trigger reflow
    cardEl.classList.add('fade-in');
  }

  // --- Navigation ---
  prevBtn.addEventListener('click', function () {
    if (currentIndex > 0) {
      currentIndex--;
      render();
    }
  });

  nextBtn.addEventListener('click', function () {
    if (currentIndex < questions.length - 1) {
      currentIndex++;
      render();
    }
  });

  // --- Submit ---
  submitBtn.addEventListener('click', function () {
    // Check if all questions answered
    var unanswered = questions.filter(function (q) {
      return answers[q.id] === undefined;
    });

    if (unanswered.length > 0) {
      var proceed = confirm(
        'You have ' + unanswered.length + ' unanswered question(s). Submit anyway?\n' +
        'Unanswered questions will be scored as 0 points.'
      );
      if (!proceed) return;
    }

    // Map shuffled answers back to original indices for scoring
    var originalAnswers = {};
    questions.forEach(function (q) {
      if (answers[q.id] !== undefined) {
        originalAnswers[q.id] = shuffledOptions[q.id][answers[q.id]].originalIndex;
      }
    });

    // Store results in sessionStorage
    var results = {
      moduleId: moduleId,
      moduleTitle: moduleData.title,
      moduleIcon: moduleData.icon,
      answers: originalAnswers,
      questions: questions
    };
    sessionStorage.setItem('quizResults', JSON.stringify(results));
    window.location.href = 'results.html';
  });

  // --- Keyboard shortcuts ---
  document.addEventListener('keydown', function (e) {
    if (e.key === 'ArrowLeft' && currentIndex > 0) {
      currentIndex--;
      render();
    } else if (e.key === 'ArrowRight' && currentIndex < questions.length - 1) {
      currentIndex++;
      render();
    } else if (e.key >= '1' && e.key <= '4' && questions.length > 0) {
      var idx = parseInt(e.key, 10) - 1;
      var qId = questions[currentIndex].id;
      if (idx < shuffledOptions[qId].length) {
        answers[qId] = idx;
        render();
      }
    }
  });

  // --- Utility ---
  function escapeHtml(text) {
    var div = document.createElement('div');
    div.appendChild(document.createTextNode(text));
    return div.innerHTML;
  }
})();
