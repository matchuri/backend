package matchuri.backend.domain.recommendation.algorithm.support;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import matchuri.backend.domain.menu.entity.CategoryType;

public record MenuDiversityTags(Set<Long> cookingMethods, Set<Long> foodCategories) {

    public static MenuDiversityTags from(List<Long> attributeIds, Map<Long, CategoryType> categoryTypes) {
        Set<Long> cookingMethods = new HashSet<>();
        Set<Long> foodCategories = new HashSet<>();
        for (Long id : attributeIds) {
            CategoryType type = categoryTypes.get(id);
            if (type == CategoryType.COOKING_METHOD) {
                cookingMethods.add(id);
            } else if (type == CategoryType.FOOD_CATEGORY) {
                foodCategories.add(id);
            }
        }
        return new MenuDiversityTags(cookingMethods, foodCategories);
    }

    public static Comparator<MenuDiversityTags> diversityOrder(Set<Long> selectedCooking, Set<Long> selectedFood) {
        return Comparator.comparing((MenuDiversityTags tags) -> tags.addsCookingMethod(selectedCooking),
                        Comparator.reverseOrder())
                .thenComparing(tags -> addsDiversity(tags.foodCategories(), selectedFood), Comparator.reverseOrder());
    }

    public boolean addsCookingMethod(Set<Long> selected) {
        return addsDiversity(cookingMethods, selected);
    }

    private static boolean addsDiversity(Set<Long> tags, Set<Long> selected) {
        return !tags.isEmpty() && !selected.isEmpty() && Collections.disjoint(tags, selected);
    }
}
