/**
 * Results Page Logic
 * Reads quiz results from sessionStorage, calculates score,
 * and renders detailed corrections.
 */
(function () {
  'use strict';

  var raw = sessionStorage.getItem('quizResults');
  if (!raw) {
    window.location.href = 'index.html';
    return;
  }

  var results = JSON.parse(raw);
  var questions = results.questions;
  var answers = results.answers;

  // --- Calculate score ---
  var totalPoints = 0;
  var earnedPoints = 0;
  var correctCount = 0;

  questions.forEach(function (q) {
    totalPoints += q.weight;
    if (answers[q.id] === q.correct) {
      earnedPoints += q.weight;
      correctCount++;
    }
  });

  var percentage = Math.round((earnedPoints / totalPoints) * 100);

  // --- Determine grade ---
  var grade, gradeClass;
  if (percentage >= 90) {
    grade = 'Excellent!';
    gradeClass = 'score-circle--excellent';
  } else if (percentage >= 70) {
    grade = 'Good Job!';
    gradeClass = 'score-circle--good';
  } else if (percentage >= 50) {
    grade = 'Keep Learning';
    gradeClass = 'score-circle--average';
  } else {
    grade = 'Needs Review';
    gradeClass = 'score-circle--poor';
  }

  // --- Render summary ---
  document.getElementById('moduleTitle').textContent = results.moduleIcon + ' ' + results.moduleTitle;
  document.title = 'Results — ' + results.moduleTitle;

  var circleEl = document.getElementById('scoreCircle');
  circleEl.className = 'score-circle ' + gradeClass;
  document.getElementById('scoreValue').textContent = earnedPoints;
  document.getElementById('scoreLabel').textContent = 'out of ' + totalPoints;

  document.getElementById('gradeText').textContent = grade;
  document.getElementById('detailText').textContent =
    correctCount + ' of ' + questions.length + ' correct (' + percentage + '%)';

  // --- Render review cards ---
  var reviewList = document.getElementById('reviewList');

  questions.forEach(function (q, index) {
    var userAnswer = answers[q.id];
    var isCorrect = userAnswer === q.correct;
    var wasAnswered = userAnswer !== undefined;

    var card = document.createElement('div');
    card.className = 'review-card ' + (isCorrect ? 'review-card--correct' : 'review-card--incorrect') + ' fade-in';

    var headerHtml =
      '<div class="review-card__header">' +
        '<span class="review-card__question">' + (index + 1) + '. ' + escapeHtml(q.question) + '</span>' +
        '<span class="review-card__points ' +
          (isCorrect ? 'review-card__points--earned' : 'review-card__points--missed') + '">' +
          (isCorrect ? '+' + q.weight : '0') + '/' + q.weight + ' pts' +
        '</span>' +
      '</div>';

    var answersHtml = '';
    if (!wasAnswered) {
      answersHtml +=
        '<div class="review-card__answer review-card__answer--user-wrong">No answer selected</div>';
    } else if (!isCorrect) {
      answersHtml +=
        '<div class="review-card__answer review-card__answer--user-wrong">Your answer: ' +
          escapeHtml(q.options[userAnswer]) + '</div>';
    }
    answersHtml +=
      '<div class="review-card__answer ' +
        (isCorrect ? 'review-card__answer--user-correct' : 'review-card__answer--correct') +
      '">' + (isCorrect ? 'Your answer: ' : 'Correct answer: ') +
        escapeHtml(q.options[q.correct]) + '</div>';

    var explanationHtml =
      '<div class="review-card__explanation">' + escapeHtml(q.explanation) + '</div>';

    card.innerHTML = headerHtml + answersHtml + explanationHtml;
    reviewList.appendChild(card);
  });

  // --- Retry button ---
  document.getElementById('retryBtn').addEventListener('click', function () {
    window.location.href = 'quiz.html?module=' + results.moduleId;
  });

  // --- Utility ---
  function escapeHtml(text) {
    var div = document.createElement('div');
    div.appendChild(document.createTextNode(text));
    return div.innerHTML;
  }
})();
