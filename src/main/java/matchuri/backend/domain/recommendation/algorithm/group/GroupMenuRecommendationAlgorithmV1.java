package matchuri.backend.domain.recommendation.algorithm.group;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import matchuri.backend.domain.menu.entity.CategoryType;
import matchuri.backend.domain.recommendation.algorithm.MenuRecommendationAlgorithm;
import matchuri.backend.domain.recommendation.algorithm.RecommendationAlgorithmType;
import matchuri.backend.domain.recommendation.algorithm.input.MenuRecommendationInput;
import matchuri.backend.domain.recommendation.algorithm.input.MenuRecommendationProfile;
import matchuri.backend.domain.recommendation.algorithm.input.TasteProfileSnapshot;
import matchuri.backend.domain.recommendation.algorithm.output.MenuRecommendationCandidateResult;
import matchuri.backend.domain.recommendation.algorithm.output.MenuRecommendationResult;
import matchuri.backend.domain.recommendation.algorithm.support.MenuDiversityTags;
import matchuri.backend.domain.recommendation.algorithm.support.RecommendationPreferenceMatchCalculator;
import matchuri.backend.domain.recommendation.algorithm.support.RecommendationScoreNormalizer;
import org.springframework.stereotype.Component;

@Component
public class GroupMenuRecommendationAlgorithmV1 implements MenuRecommendationAlgorithm {

    private static final String VERSION = "v1.3";
    private static final long NO_SELECTABLE_MENU = -1;
    private static final double PARTICIPANT_PREFERENCE_SCORE = 50.0;
    private static final double DISLIKED_MENU_PENALTY = 25.0;

    @Override
    public RecommendationAlgorithmType type() {
        return RecommendationAlgorithmType.GROUP;
    }

    @Override
    public String version() {
        return VERSION;
    }

    @Override
    public MenuRecommendationResult recommend(MenuRecommendationInput input) {
        Set<Long> restrictedIngredientIds = collectRestrictionIngredientIds(input.participants());
        Set<Long> excludedMenuIds = new HashSet<>(input.recentSelectedMenuIds());
        excludedMenuIds.addAll(input.recentlySkippedMenuIds());

        List<ScoredMenu> scoredMenus = input.menus().stream()
                .filter(menu -> !containsAny(menu.ingredientIds(), restrictedIngredientIds))
                .filter(menu -> !excludedMenuIds.contains(menu.menuId()))
                .map(menu -> score(menu, input.participants(), input.attributeCategoryTypes()))
                .sorted(Comparator.comparing(ScoredMenu::totalScore).reversed()
                        .thenComparing(scoredMenu -> scoredMenu.menu().menuId()))
                .toList();

        List<ScoredMenu> selected = selectCandidates(scoredMenus, input.candidateLimit(), input.participants().size());
        return new MenuRecommendationResult(type(), version(), toCandidates(selected));
    }

    private List<ScoredMenu> selectCandidates(List<ScoredMenu> ranked, int limit, int participantCount) {
        List<ScoredMenu> baseline = ranked.subList(0, Math.min(limit, ranked.size()));
        if (baseline.size() < 2) {
            return baseline;
        }
        List<ScoredMenu> remaining = new ArrayList<>(ranked);
        List<ScoredMenu> selected = new ArrayList<>();
        Set<Long> selectedCooking = new HashSet<>();
        Set<Long> selectedFood = new HashSet<>();
        Comparator<ScoredMenu> tieOrder = Comparator
                .comparing(ScoredMenu::tags, MenuDiversityTags.diversityOrder(selectedCooking, selectedFood))
                .thenComparing(menu -> menu.menu().menuId());
        for (ScoredMenu original : baseline) {
            ScoredMenu next = remaining.stream()
                    .takeWhile(menu -> Double.compare(menu.totalScore(), original.totalScore()) == 0)
                    .min(tieOrder)
                    .orElseThrow();
            selected.add(next);
            selectedCooking.addAll(next.tags().cookingMethods());
            selectedFood.addAll(next.tags().foodCategories());
            remaining.remove(next);
        }
        for (int member = 0; member < participantCount; member++) {
            if (bestSelectableMatch(selected, member) < bestSelectableMatch(baseline, member)) {
                return baseline;
            }
        }
        return selected;
    }

    private long bestSelectableMatch(List<ScoredMenu> menus, int member) {
        // A member's preference denominator is fixed across menus, so comparing match counts compares match rates.
        return menus.stream().mapToLong(menu -> menu.selectableMatchCounts()[member]).max().orElse(NO_SELECTABLE_MENU);
    }

    private ScoredMenu score(
            MenuRecommendationProfile menu,
            List<TasteProfileSnapshot> participants,
            Map<Long, CategoryType> categoryTypes
    ) {
        long preferenceMatchingCount = 0;
        double preferenceScore = 0;
        int dislikedMemberCount = 0;

        long[] selectableMatchCounts = new long[participants.size()];
        for (int member = 0; member < participants.size(); member++) {
            TasteProfileSnapshot participant = participants.get(member);
            var preferenceMatch = RecommendationPreferenceMatchCalculator.calculate(
                    menu.attributeCategoryIds(),
                    participant.preferredAttributeCategoryIds(),
                    categoryTypes
            );
            long participantMatchingCount = preferenceMatch.matchingCount();
            preferenceMatchingCount += participantMatchingCount;

            if (preferenceMatch.preferredUnitCount() > 0) {
                preferenceScore += participantMatchingCount
                        * (PARTICIPANT_PREFERENCE_SCORE / preferenceMatch.preferredUnitCount());
            }

            if (participant.dislikedMenuItemIds().contains(menu.menuId())) {
                dislikedMemberCount++;
                selectableMatchCounts[member] = NO_SELECTABLE_MENU;
            } else {
                selectableMatchCounts[member] = participantMatchingCount;
            }
        }

        double dislikedPenalty = dislikedMemberCount * DISLIKED_MENU_PENALTY;
        double rawScore = preferenceScore - dislikedPenalty;
        double maxPossibleScore = participants.stream()
                .filter(participant -> !participant.preferredAttributeCategoryIds().isEmpty())
                .count() * PARTICIPANT_PREFERENCE_SCORE;

        return new ScoredMenu(
                menu,
                MenuDiversityTags.from(menu.attributeCategoryIds(), categoryTypes),
                selectableMatchCounts,
                preferenceMatchingCount,
                dislikedMemberCount,
                preferenceScore,
                dislikedPenalty,
                RecommendationScoreNormalizer.normalize(rawScore, maxPossibleScore),
                rawScore
        );
    }

    private List<MenuRecommendationCandidateResult> toCandidates(List<ScoredMenu> scoredMenus) {
        return IntStream.range(0, scoredMenus.size())
                .mapToObj(index -> {
                    ScoredMenu scoredMenu = scoredMenus.get(index);

                    return new MenuRecommendationCandidateResult(
                            scoredMenu.menu().menuId(),
                            index + 1,
                            scoredMenu.normalizedScore(),
                            Map.of(
                                    "preferenceMatchingCount", scoredMenu.preferenceMatchingCount(),
                                    "dislikedMemberCount", scoredMenu.dislikedMemberCount(),
                                    "preferenceScore", scoredMenu.preferenceScore(),
                                    "dislikedPenalty", scoredMenu.dislikedPenalty(),
                                    "normalizedScore", scoredMenu.normalizedScore(),
                                    "rawScore", scoredMenu.totalScore()
                            ),
                            Map.of(
                                    "participantCount", scoredMenu.selectableMatchCounts().length
                            )
                    );
                })
                .toList();
    }

    private Set<Long> collectRestrictionIngredientIds(List<TasteProfileSnapshot> participants) {
        Set<Long> restrictedIngredientIds = new HashSet<>();

        for (TasteProfileSnapshot participant : participants) {
            restrictedIngredientIds.addAll(participant.restrictionIngredientIds());
        }

        return restrictedIngredientIds;
    }

    private boolean containsAny(List<Long> sourceIds, Set<Long> targetIds) {
        return sourceIds.stream()
                .anyMatch(targetIds::contains);
    }

    private record ScoredMenu(
            MenuRecommendationProfile menu,
            MenuDiversityTags tags,
            long[] selectableMatchCounts,
            long preferenceMatchingCount,
            int dislikedMemberCount,
            double preferenceScore,
            double dislikedPenalty,
            double normalizedScore,
            double totalScore
    ) {
    }
}
