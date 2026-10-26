package com.qrattend.attempt;

import com.qrattend.exam.Exam;
import com.qrattend.exam.Question;
import com.qrattend.exam.QuestionOption;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ShuffleService {

    private final AttemptQuestionRepository attemptQuestionRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * Fisher-Yates shuffle algorithm using SplittableRandom (O(n), uniform).
     */
    public <T> List<T> permute(List<T> items, SplittableRandom rng) {
        List<T> list = new ArrayList<>(items);
        for (int i = list.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1); // 0 .. i
            T temp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, temp);
        }
        return list;
    }

    /**
     * Shuffles questions and options for an attempt upon first transition to IN_PROGRESS.
     * Idempotent: If attempt_question records already exist, returns them directly.
     */
    @Transactional
    public List<AttemptQuestion> shuffleForAttempt(
            ExamAttempt attempt,
            Exam exam,
            List<Question> questions,
            Map<Long, List<QuestionOption>> optionsByQuestion
    ) {
        List<AttemptQuestion> existing = attemptQuestionRepository.findByIdAttemptIdOrderByOrderNoAsc(attempt.getId());
        if (!existing.isEmpty()) {
            return existing;
        }

        long seed;
        if (attempt.getShuffleSeed() != null) {
            seed = attempt.getShuffleSeed();
        } else {
            seed = secureRandom.nextLong();
            attempt.setShuffleSeed(seed);
        }

        // 1. Shuffle Questions
        List<Question> sortedQuestions = new ArrayList<>(questions);
        sortedQuestions.sort(Comparator.comparing(Question::getOrderNo));

        List<Question> orderedQuestions;
        if (Boolean.TRUE.equals(exam.getShuffleQuestions()) && sortedQuestions.size() > 1) {
            SplittableRandom qRng = new SplittableRandom(seed);
            orderedQuestions = permute(sortedQuestions, qRng);
        } else {
            orderedQuestions = sortedQuestions;
        }

        // 2. Shuffle Options and save AttemptQuestion snapshots
        List<AttemptQuestion> savedRecords = new ArrayList<>();
        int orderNo = 1;

        for (Question q : orderedQuestions) {
            String optionOrderStr = null;

            if (!"ESSAY".equals(q.getKind())) {
                List<QuestionOption> rawOptions = optionsByQuestion.getOrDefault(q.getId(), Collections.emptyList());
                List<QuestionOption> sortedOptions = new ArrayList<>(rawOptions);
                sortedOptions.sort(Comparator.comparing(QuestionOption::getOrderNo));

                if (Boolean.TRUE.equals(exam.getShuffleOptions()) && sortedOptions.size() > 1) {
                    long optSeed = seed ^ (q.getId() * 0x9E3779B97F4A7C15L);
                    SplittableRandom optRng = new SplittableRandom(optSeed);

                    // Separate normal options from pinned options (pin_last [AGENT-ADDED NEW-014])
                    List<QuestionOption> unpinned = new ArrayList<>();
                    List<QuestionOption> pinned = new ArrayList<>();

                    for (QuestionOption opt : sortedOptions) {
                        if (Boolean.TRUE.equals(opt.getPinLast())) {
                            pinned.add(opt);
                        } else {
                            unpinned.add(opt);
                        }
                    }

                    List<QuestionOption> permutedUnpinned = permute(unpinned, optRng);
                    List<QuestionOption> finalOptions = new ArrayList<>(permutedUnpinned);
                    finalOptions.addAll(pinned); // Pinned options remain at the end in their original relative order

                    optionOrderStr = finalOptions.stream()
                            .map(o -> String.valueOf(o.getId()))
                            .collect(Collectors.joining(","));
                } else {
                    optionOrderStr = sortedOptions.stream()
                            .map(o -> String.valueOf(o.getId()))
                            .collect(Collectors.joining(","));
                }
            }

            AttemptQuestion aq = AttemptQuestion.builder()
                    .id(new AttemptQuestionId(attempt.getId(), q.getId()))
                    .orderNo(orderNo++)
                    .optionOrder(optionOrderStr)
                    .build();

            savedRecords.add(attemptQuestionRepository.save(aq));
        }

        return savedRecords;
    }
}
