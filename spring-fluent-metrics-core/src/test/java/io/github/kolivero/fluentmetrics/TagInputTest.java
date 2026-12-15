package io.github.kolivero.fluentmetrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.micrometer.core.instrument.Tags;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TagInputTest {

  private final List<String> drops = new ArrayList<>();
  private final TagDropListener recorder = (key, reason) -> drops.add(key + ":" + reason);

  @Test
  void add_returnsNewTagsAndLeavesTheOriginalUnchanged() {
    Tags original = Tags.of("region", "eu");

    Tags updated = TagInput.add(original, "channel", "web", recorder);

    assertThat(original).isEqualTo(Tags.of("region", "eu"));
    assertThat(updated).isEqualTo(Tags.of("region", "eu", "channel", "web"));
    assertThat(drops).isEmpty();
  }

  @Test
  void add_withTheSameKeyTwice_keepsTheLaterValue() {
    Tags first = TagInput.add(Tags.empty(), "region", "eu", recorder);

    Tags second = TagInput.add(first, "region", "us", recorder);

    assertThat(second).isEqualTo(Tags.of("region", "us"));
    assertThat(first).isEqualTo(Tags.of("region", "eu"));
  }

  @Test
  void add_withNullValue_dropsTagAndNotifiesListener() {
    Tags base = Tags.of("region", "eu");

    Tags result = TagInput.add(base, "region", null, recorder);

    assertThat(result).isEqualTo(base);
    assertThat(drops).containsExactly("region:NULL_VALUE");
  }

  @Test
  void add_withBlankValue_dropsTagAndNotifiesListener() {
    Tags result = TagInput.add(Tags.empty(), "region", "   ", recorder);

    assertThat(result).isEqualTo(Tags.empty());
    assertThat(drops).containsExactly("region:BLANK_VALUE");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"  "})
  void add_withNullOrBlankKey_throws(String key) {
    assertThatThrownBy(() -> TagInput.add(Tags.empty(), key, "eu", recorder))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Tag key");
  }

  @Test
  void addAll_withMixedEntries_addsValidOnesAndReportsTheRest() {
    Map<String, String> input = new LinkedHashMap<>();
    input.put("region", "eu");
    input.put("channel", null);
    input.put("tier", " ");
    input.put("provider", "stripe");

    Tags result = TagInput.addAll(Tags.empty(), input, recorder);

    assertThat(result).isEqualTo(Tags.of("region", "eu", "provider", "stripe"));
    assertThat(drops).containsExactly("channel:NULL_VALUE", "tier:BLANK_VALUE");
  }

  @Test
  void addPairs_addsEachKeyValuePair() {
    Tags result =
        TagInput.addPairs(
            Tags.of("a", "1"), new String[] {"region", "eu", "channel", "web"}, recorder);

    assertThat(result).isEqualTo(Tags.of("a", "1", "region", "eu", "channel", "web"));
  }

  @Test
  void addPairs_withOddNumberOfArguments_throwsWithHelpfulMessage() {
    assertThatThrownBy(() ->
            TagInput.addPairs(Tags.empty(), new String[] {"region", "eu", "dangling"}, recorder))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("key/value pairs")
        .hasMessageContaining("3");
  }

  @Test
  void addPairs_withNullOrEmptyArray_returnsTheSameInstance() {
    Tags base = Tags.of("a", "1");

    assertThat(TagInput.addPairs(base, null, recorder)).isSameAs(base);
    assertThat(TagInput.addPairs(base, new String[0], recorder)).isSameAs(base);
  }

  @Test
  void addPairs_withNullValueInAPair_dropsItAndNotifiesListener() {
    Tags result =
        TagInput.addPairs(Tags.empty(), new String[] {"region", null, "tier", "gold"}, recorder);

    assertThat(result).isEqualTo(Tags.of("tier", "gold"));
    assertThat(drops).containsExactly("region:NULL_VALUE");
  }

  @Test
  void ignoreListener_acceptsDropsSilently() {
    Tags result = TagInput.add(Tags.empty(), "region", null, TagDropListener.IGNORE);

    assertThat(result).isEqualTo(Tags.empty());
  }
}
