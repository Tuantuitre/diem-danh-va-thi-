package com.qrattend.attempt;

import com.qrattend.exam.Exam;
import com.qrattend.exam.Question;
import com.qrattend.exam.QuestionOption;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShuffleServiceTest {

    @Mock
    private AttemptQuestionRepository attemptQuestionRepository;

    @InjectMocks
    private ShuffleService shuffleService;

    @Test
    @DisplayName("Permute: produces valid permutation with all items and no duplicates")
    void testPermuteValidity() {
        List<Integer> original = List.of(1, 2, 3, 4, 5, 6, 7, 8);
        SplittableRandom rng = new SplittableRandom(12345L);

        List<Integer> permuted = shuffleService.permute(original, rng);

        assertThat(permuted).hasSameSizeAs(original);
        assertThat(permuted).containsExactlyInAnyOrderElementsOf(original);
    }

    @Test
    @DisplayName("Permute: same seed produces identical permutation")
    void testSameSeedReproducibility() {
        List<String> items = List.of("A", "B", "C", "D", "E", "F");

        List<String> perm1 = shuffleService.permute(items, new SplittableRandom(42L));
        List<String> perm2 = shuffleService.permute(items, new SplittableRandom(42L));

        assertThat(perm1).isEqualTo(perm2);
    }

    @Test
    @DisplayName("Permute: different seeds produce different permutations for n >= 8")
    void testDifferentSeedsProduceDifferentOrder() {
        List<Integer> items = List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);

        List<Integer> perm1 = shuffleService.permute(items, new SplittableRandom(100L));
        List<Integer> perm2 = shuffleService.permute(items, new SplittableRandom(200L));

        assertThat(perm1).isNotEqualTo(perm2);
    }

    @Test
    @DisplayName("Chi-Square Test: 20,000 runs on n=5 verifies uniform distribution (deviation <= 5%)")
    void testChiSquareUniformity() {
        int n = 5;
        int trials = 20_000;
        List<Integer> items = List.of(0, 1, 2, 3, 4);

        // counts[item][position]
        int[][] counts = new int[n][n];
        SplittableRandom rng = new SplittableRandom(99999L);

        for (int t = 0; t < trials; t++) {
            List<Integer> perm = shuffleService.permute(items, rng);
            for (int pos = 0; pos < n; pos++) {
                int val = perm.get(pos);
                counts[val][pos]++;
            }
        }

        double expected = (double) trials / n; // 4000
        double maxDeviation = 0.05 * expected; // 5% = 200

        for (int val = 0; val < n; val++) {
            for (int pos = 0; pos < n; pos++) {
                int observed = counts[val][pos];
                double diff = Math.abs(observed - expected);
                assertThat(diff)
                        .withFailMessage("Item %d at pos %d: observed %d, expected %.0f, diff %.1f exceeds max allowed %.1f",
                                val, pos, observed, expected, diff, maxDeviation)
                        .isLessThanOrEqualTo(maxDeviation);
            }
        }
    }

    @Test
    @DisplayName("pin_last: Pinned options always remain at the end in their original relative order")
    void testPinLastPreservedAtEnd() {
        ExamAttempt attempt = ExamAttempt.builder().id(100L).shuffleSeed(12345L).build();
        Exam exam = Exam.builder().id(1L).shuffleQuestions(false).shuffleOptions(true).build();

        Question q = Question.builder().id(10L).examId(1L).kind("SINGLE").orderNo(1).build();

        QuestionOption opt1 = QuestionOption.builder().id(101L).orderNo(1).pinLast(false).content("Opt 1").build();
        QuestionOption opt2 = QuestionOption.builder().id(102L).orderNo(2).pinLast(false).content("Opt 2").build();
        QuestionOption opt3 = QuestionOption.builder().id(103L).orderNo(3).pinLast(false).content("Opt 3").build();
        QuestionOption opt4 = QuestionOption.builder().id(104L).orderNo(4).pinLast(true).content("Tất cả đáp án trên").build();

        when(attemptQuestionRepository.findByIdAttemptIdOrderByOrderNoAsc(100L))
                .thenReturn(Collections.emptyList());

        when(attemptQuestionRepository.save(any(AttemptQuestion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        List<AttemptQuestion> results = shuffleService.shuffleForAttempt(
                attempt,
                exam,
                List.of(q),
                Map.of(10L, List.of(opt1, opt2, opt3, opt4))
        );

        assertThat(results).hasSize(1);
        AttemptQuestion aq = results.get(0);
        assertThat(aq.getOptionOrder()).isNotNull();

        String[] parts = aq.getOptionOrder().split(",");
        assertThat(parts).hasSize(4);

        // The last element MUST be 104 (the pinned option)
        assertThat(parts[3]).isEqualTo("104");

        // The first 3 elements must contain 101, 102, 103 in some order
        List<String> firstThree = List.of(parts[0], parts[1], parts[2]);
        assertThat(firstThree).containsExactlyInAnyOrder("101", "102", "103");
    }

    @Test
    @DisplayName("Idempotency: existing AttemptQuestion records are returned directly without re-shuffling")
    void testShuffleIdempotency() {
        ExamAttempt attempt = ExamAttempt.builder().id(200L).build();
        Exam exam = Exam.builder().id(1L).build();

        AttemptQuestion existingAq = AttemptQuestion.builder()
                .id(new AttemptQuestionId(200L, 5L))
                .orderNo(1)
                .optionOrder("51,52")
                .build();

        when(attemptQuestionRepository.findByIdAttemptIdOrderByOrderNoAsc(200L))
                .thenReturn(List.of(existingAq));

        List<AttemptQuestion> result = shuffleService.shuffleForAttempt(
                attempt,
                exam,
                Collections.emptyList(),
                Collections.emptyMap()
        );

        assertThat(result).containsExactly(existingAq);
        verify(attemptQuestionRepository, never()).save(any());
    }
}
