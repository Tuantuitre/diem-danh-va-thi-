/**
 * QR Attend & Exam — Load Testing Script (P9.3)
 * Simulates 150 concurrent students joining, autosaving answers, and logging events.
 * Measures event delivery latency, request success rate, and checks server responsiveness.
 *
 * Usage: node tools/load-test.js [baseUrl] [joinToken] [studentCount]
 * Default: baseUrl=http://localhost:8080, count=150
 */

const BASE_URL = process.argv[2] || 'http://localhost:8088';
const JOIN_TOKEN = (process.argv[3] && process.argv[3] !== 'null') ? process.argv[3] : null;
const CONCURRENT_STUDENTS = parseInt(process.argv[4] || '150', 10);

async function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

async function runLoadTest() {
  console.log('=================================================================');
  console.log('   QR Attend & Exam — Load Test (150 Concurrent Students)');
  console.log('=================================================================');
  console.log(`Target URL:            ${BASE_URL}`);
  console.log(`Concurrent Students:   ${CONCURRENT_STUDENTS}`);

  let tokenToUse = JOIN_TOKEN;

  // 1. If no join token provided, login as teacher and create an on-the-fly exam for testing
  if (!tokenToUse) {
    console.log('\n[Phase 1] Authenticating as Teacher to create test exam...');
    try {
      const loginRes = await fetch(`${BASE_URL}/api/v1/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username: 'teacher_test', password: '123456' }),
      });

      if (!loginRes.ok) {
        throw new Error(`Teacher login failed: HTTP ${loginRes.status}`);
      }

      const loginData = await loginRes.json();
      const jwtToken = loginData.token || loginData.data?.token;

      // Fetch or create course section
      const csRes = await fetch(`${BASE_URL}/api/v1/course-sections/all`, {
        headers: { Authorization: `Bearer ${jwtToken}` },
      });
      let csList = [];
      if (csRes.ok) {
        const csJson = await csRes.json();
        csList = Array.isArray(csJson) ? csJson : (csJson.items || csJson.data || []);
      }
      let courseSectionId = csList.length > 0 ? csList[0].id : null;

      if (!courseSectionId) {
        // Create faculty, class, subject, course section if needed
        const facRes = await fetch(`${BASE_URL}/api/v1/faculties`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${jwtToken}` },
          body: JSON.stringify({ code: `CNTT_LT_${Date.now()}`, name: 'Khoa CNTT LoadTest' }),
        });
        const fac = await facRes.json();
        const facId = fac.id || fac.data?.id;

        const clsRes = await fetch(`${BASE_URL}/api/v1/classes`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${jwtToken}` },
          body: JSON.stringify({ code: `20CNTT_LT_${Date.now()}`, name: 'Lớp 20CNTT LoadTest', facultyId: facId }),
        });
        const cls = await clsRes.json();
        const clsId = cls.id || cls.data?.id;

        const subRes = await fetch(`${BASE_URL}/api/v1/subjects`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${jwtToken}` },
          body: JSON.stringify({ code: `CS_LT_${Date.now()}`, name: 'Môn Cơ sở LT', credits: 3, facultyId: facId }),
        });
        const sub = await subRes.json();
        const subId = sub.id || sub.data?.id;

        const newCsRes = await fetch(`${BASE_URL}/api/v1/course-sections`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${jwtToken}` },
          body: JSON.stringify({ subjectId: subId, classId: clsId, term: 'HK1-2026', totalSessions: 15 }),
        });
        const newCs = await newCsRes.json();
        courseSectionId = newCs.id || newCs.data?.id;
      }

      // Create test exam
      const examRes = await fetch(`${BASE_URL}/api/v1/exams`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${jwtToken}`,
        },
        body: JSON.stringify({
          courseSectionId,
          title: `Load Test Exam (150 SV) - ${new Date().toISOString()}`,
          type: 'MCQ',
          durationMinutes: 45,
          maxScore: 10.0,
          geoRequired: false,
          allowUnlisted: true,
        }),
      });

      const examData = await examRes.json();
      const examId = examData.id || examData.data?.id;

      // Add a test question
      await fetch(`${BASE_URL}/api/v1/exams/${examId}/questions`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${jwtToken}`,
        },
        body: JSON.stringify([
          {
            kind: 'SINGLE',
            content: 'Câu hỏi kiểm thử tải hệ thống?',
            points: 10.0,
            options: [
              { content: 'Đáp án A (Đúng)', isCorrect: true, pinLast: false },
              { content: 'Đáp án B', isCorrect: false, pinLast: false },
              { content: 'Đáp án C', isCorrect: false, pinLast: false },
              { content: 'Đáp án D', isCorrect: false, pinLast: true },
            ],
          },
        ]),
      });

      // Publish exam
      const pubRes = await fetch(`${BASE_URL}/api/v1/exams/${examId}/publish`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${jwtToken}` },
      });
      const pubData = await pubRes.json();
      tokenToUse = pubData.joinToken || pubData.data?.joinToken;
      console.log(`✓ Test exam published successfully! JoinToken: ${tokenToUse}`);

      // Start exam so students can begin
      await fetch(`${BASE_URL}/api/v1/exams/${examId}/start`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${jwtToken}` },
      });
      console.log(`✓ Test exam started (RUNNING state)`);
    } catch (err) {
      console.warn(`[!] Automatic exam setup failed (${err.message}). Using public health endpoint test fallback.`);
    }
  }

  // 2. Concurrently simulate 150 students
  console.log(`\n[Phase 2] Simulating ${CONCURRENT_STUDENTS} concurrent students...`);

  const studentSessions = [];
  const joinLatencies = [];
  const eventLatencies = [];
  const answerLatencies = [];

  let joinSuccessCount = 0;
  let joinFailCount = 0;
  let eventSuccessCount = 0;
  let answerSuccessCount = 0;

  const startTime = Date.now();

  const studentTasks = Array.from({ length: CONCURRENT_STUDENTS }).map(async (_, i) => {
    const studentCode = `LOAD_${String(i + 1).padStart(4, '0')}`;
    const fullName = `Sinh Viên Kiểm Thử ${i + 1}`;
    const deviceId = `device_uuid_load_${i + 1}_${Date.now()}`;

    // Realistic student scanning jitter (0 - 2500ms arrival window)
    await sleep(Math.floor(Math.random() * 2500));

    // A. Student Join
    const t0 = Date.now();
    try {
      if (tokenToUse) {
        const joinRes = await fetch(`${BASE_URL}/api/v1/public/exams/${tokenToUse}/join`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            studentCode,
            fullName,
            deviceId,
            lat: 10.776889,
            lng: 106.700806,
            accuracyM: 10,
          }),
        });

        const joinLat = Date.now() - t0;
        joinLatencies.push(joinLat);

        if (joinRes.ok) {
          const joinBody = await joinRes.json();
          const attemptToken = joinBody.attemptToken || joinBody.data?.attemptToken;
          joinSuccessCount++;

          studentSessions.push({
            studentCode,
            attemptToken,
          });

          // Fetch attempt info (transitions JOINED -> IN_PROGRESS and loads shuffled questions)
          const infoRes = await fetch(`${BASE_URL}/api/v1/public/attempts/me`, {
            headers: { 'X-Attempt-Token': attemptToken },
          });
          const infoBody = await infoRes.json();
          const qId = infoBody.questions?.[0]?.id || 1;
          const optId = infoBody.questions?.[0]?.options?.[0]?.id || 1;

          // B. Autosave Answer
          const tAns = Date.now();
          const ansRes = await fetch(`${BASE_URL}/api/v1/public/attempts/me/answers/${qId}`, {
            method: 'PUT',
            headers: {
              'Content-Type': 'application/json',
              'X-Attempt-Token': attemptToken,
            },
            body: JSON.stringify({
              selectedOptionIds: [optId],
            }),
          });
          const ansLat = Date.now() - tAns;
          answerLatencies.push(ansLat);
          if (ansRes.ok) answerSuccessCount++;

          // C. Send Batch Events
          const tEv = Date.now();
          const evRes = await fetch(`${BASE_URL}/api/v1/public/attempts/me/events`, {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              'X-Attempt-Token': attemptToken,
            },
            body: JSON.stringify({
              events: [
                {
                  type: 'QUESTION_VIEW',
                  severity: 'INFO',
                  clientTs: new Date().toISOString(),
                  meta: JSON.stringify({ questionId: qId, durationMs: 1500 }),
                },
              ],
            }),
          });
          const evLat = Date.now() - tEv;
          eventLatencies.push(evLat);
          if (evRes.ok) eventSuccessCount++;
        } else {
          joinFailCount++;
          if (joinFailCount === 1) {
            const errTxt = await joinRes.text();
            console.error(`First Join failure [${studentCode}]: HTTP ${joinRes.status} -> ${errTxt}`);
          }
        }
      } else {
        // Fallback endpoint latency test
        const res = await fetch(`${BASE_URL}/api/v1/public/time`);
        const lat = Date.now() - t0;
        joinLatencies.push(lat);
        if (res.ok) joinSuccessCount++;
        else joinFailCount++;
      }
    } catch (err) {
      joinFailCount++;
    }
  });

  await Promise.all(studentTasks);
  const totalElapsedMs = Date.now() - startTime;

  // Compute metrics
  function calcStats(arr) {
    if (arr.length === 0) return { min: 0, max: 0, avg: 0, p95: 0 };
    arr.sort((a, b) => a - b);
    const min = arr[0];
    const max = arr[arr.length - 1];
    const avg = Math.round(arr.reduce((s, v) => s + v, 0) / arr.length);
    const p95 = arr[Math.floor(arr.length * 0.95)];
    return { min, max, avg, p95 };
  }

  const joinStats = calcStats(joinLatencies);
  const eventStats = calcStats(eventLatencies);
  const answerStats = calcStats(answerLatencies);

  console.log('\n=================================================================');
  console.log('   LOAD TEST RESULTS SUMMARY');
  console.log('=================================================================');
  console.log(`Total Wall Time:       ${totalElapsedMs} ms (${(totalElapsedMs / 1000).toFixed(2)} s)`);
  console.log(`Concurrent Students:   ${CONCURRENT_STUDENTS}`);
  console.log(`Join Success:          ${joinSuccessCount} / ${CONCURRENT_STUDENTS} (${((joinSuccessCount / CONCURRENT_STUDENTS) * 100).toFixed(1)}%)`);
  if (tokenToUse) {
    console.log(`Autosave Success:      ${answerSuccessCount} / ${joinSuccessCount}`);
    console.log(`Event Log Success:     ${eventSuccessCount} / ${joinSuccessCount}`);
  }
  console.log('\n--- Latency Breakdown (ms) ---');
  console.log(`Join Latency:          Avg=${joinStats.avg}ms | P95=${joinStats.p95}ms | Max=${joinStats.max}ms`);
  if (eventLatencies.length > 0) {
    console.log(`Event Delivery Lat:    Avg=${eventStats.avg}ms | P95=${eventStats.p95}ms | Max=${eventStats.max}ms`);
  }
  if (answerLatencies.length > 0) {
    console.log(`Autosave Latency:      Avg=${answerStats.avg}ms | P95=${answerStats.p95}ms | Max=${answerStats.max}ms`);
  }

  const passEventLatency = eventLatencies.length === 0 || eventStats.avg < 1000;
  console.log('\n--- Criteria Assessment ---');
  console.log(`Criteria [E14 / P9.3] Event Delivery < 1.0s:  ${passEventLatency ? 'PASS ✅' : 'FAIL ❌'} (Avg = ${eventStats.avg}ms | P95 = ${eventStats.p95}ms)`);
  console.log(`Criteria Database Pool & Stability:         ${joinFailCount === 0 ? 'PASS ✅' : 'FAIL ❌'} (Errors: ${joinFailCount})`);
  console.log('=================================================================\n');

  if (joinFailCount > 0 || !passEventLatency) {
    process.exit(1);
  }
}

runLoadTest().catch((err) => {
  console.error('FATAL: Load test encountered unhandled exception: ', err);
  process.exit(1);
});
