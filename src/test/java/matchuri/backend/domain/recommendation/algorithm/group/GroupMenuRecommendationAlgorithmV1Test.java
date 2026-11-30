package matchuri.backend.domain.recommendation.algorithm.group;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import matchuri.backend.domain.menu.entity.CategoryType;
import matchuri.backend.domain.recommendation.algorithm.RecommendationAlgorithmType;
import matchuri.backend.domain.recommendation.algorithm.RecommendationTargetType;
import matchuri.backend.domain.recommendation.algorithm.input.MenuRecommendationInput;
import matchuri.backend.domain.recommendation.algorithm.input.MenuRecommendationProfile;
import matchuri.backend.domain.recommendation.algorithm.input.RecommendationContextSnapshot;
import matchuri.backend.domain.recommendation.algorithm.input.TasteProfileSnapshot;
import matchuri.backend.domain.recommendation.algorithm.output.MenuRecommendationCandidateResult;
import matchuri.backend.domain.recommendation.algorithm.output.MenuRecommendationResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GroupMenuRecommendationAlgorithmV1Test {

    private static final Map<Long, CategoryType> TYPES = Map.of(
            10L, CategoryType.COOKING_METHOD, 11L, CategoryType.COOKING_METHOD,
            20L, CategoryType.FOOD_CATEGORY, 21L, CategoryType.FOOD_CATEGORY);
    private final GroupMenuRecommendationAlgorithmV1 algorithm = new GroupMenuRecommendationAlgorithmV1();

    @Test
    @DisplayName("그룹 추천 응답 점수는 0에서 100 사이로 정규화하고 원점수는 메타에 남긴다")
    void recommendNormalizesGroupCandidateScore() {
        TasteProfileSnapshot firstParticipant = new TasteProfileSnapshot(
                1L,
                "1",
                List.of(10L),
                List.of(),
                List.of()
        );
        TasteProfileSnapshot secondParticipant = new TasteProfileSnapshot(
                2L,
                "2",
                List.of(10L),
                List.of(),
                List.of()
        );
        TasteProfileSnapshot thirdParticipant = new TasteProfileSnapshot(
                3L,
                "3",
                List.of(10L),
                List.of(),
                List.of()
        );
        MenuRecommendationInput input = new MenuRecommendationInput(
                RecommendationTargetType.GROUP,
                List.of(firstParticipant, secondParticipant, thirdParticipant),
                List.of(
                        new MenuRecommendationProfile(1L, "M1", "메뉴1", List.of(10L), List.of())
                ),
                RecommendationContextSnapshot.of("{}"),
                3,
                List.of(),
                List.of(),
                Map.of()
        );

        MenuRecommendationResult result = algorithm.recommend(input);

        assertThat(result.algorithmType()).isEqualTo(RecommendationAlgorithmType.GROUP);
        assertThat(result.algorithmVersion()).isEqualTo("v1.3");
        assertThat(result.candidates().getFirst().score()).isEqualTo(100.0);
        assertThat(result.candidates().getFirst().scoreBreakdown().get("rawScore")).isEqualTo(150.0);
    }

    @Test
    void tiesUseKnownDisjointCookingThenCuisineThenMenuIdAcrossTheWholeList() {
        var menus = List.of(menu(7, 11L, 21L), menu(6, 11L, 21L), menu(5, 11L, 20L), menu(4, 10L, 21L),
                menu(3, 10L, 11L), menu(2), menu(1, 10L, 20L));
        // Rank 2 gets a new method and cuisine. At rank 3 neither tag can add diversity.
        assertThat(recommend(List.of(), menus, List.of())).extracting(MenuRecommendationCandidateResult::menuId)
                .containsExactly(1L, 6L, 2L);
    }

    @Test
    void equalDisplayedZerosWithDifferentRawScoresAreNotTies() {
        var member = new TasteProfileSnapshot(1L, "1", List.of(), List.of(), List.of(4L));
        var menus = List.of(menu(1, 10L), menu(2, 10L), menu(3, 10L), menu(4, 11L));
        assertThat(recommend(List.of(member), menus, List.of())).extracting(MenuRecommendationCandidateResult::menuId)
                .containsExactly(1L, 2L, 3L);
    }

    @Test
    void preservesOnlyNonDislikedOptionEvenWhenMemberHasNoPreferences() {
        var first = new TasteProfileSnapshot(1L, "1", List.of(), List.of(), List.of(1L, 2L, 4L));
        var second = new TasteProfileSnapshot(2L, "2", List.of(), List.of(), List.of(3L));
        var menus = List.of(menu(1, 10L), menu(2, 10L), menu(3, 10L), menu(4, 11L));
        assertThat(recommend(List.of(first, second), menus, List.of()))
                .extracting(MenuRecommendationCandidateResult::menuId).containsExactly(1L, 2L, 3L);
    }

    @Test
    void appliesRestrictionsRecentSelectionsAndSkipBeforeSelectingFromAShortList() {
        var member = new TasteProfileSnapshot(1L, "1", List.of(), List.of(99L), List.of());
        var restricted = new MenuRecommendationProfile(3L, "M3", "제한 메뉴", List.of(11L), List.of(99L));
        var menus = List.of(menu(1, 10L), menu(2, 10L), restricted, menu(4, 11L));
        var input = new MenuRecommendationInput(RecommendationTargetType.GROUP, List.of(member), menus,
                null, 3, List.of(1L), List.of(4L), Map.of(), TYPES);
        assertThat(algorithm.recommend(input).candidates()).extracting(MenuRecommendationCandidateResult::menuId)
                .containsExactly(2L);
        assertThat(recommend(List.of(member), menus, List.of(1L, 2L, 4L))).isEmpty();
    }

    private List<MenuRecommendationCandidateResult> recommend(List<TasteProfileSnapshot> members,
            List<MenuRecommendationProfile> menus, List<Long> skipped) {
        return algorithm.recommend(new MenuRecommendationInput(RecommendationTargetType.GROUP, members, menus,
                null, 3, List.of(), skipped, Map.of(), TYPES)).candidates();
    }

    private MenuRecommendationProfile menu(long id, Long... tags) {
        return new MenuRecommendationProfile(id, "M" + id, "메뉴" + id, List.of(tags), List.of());
    }
}
