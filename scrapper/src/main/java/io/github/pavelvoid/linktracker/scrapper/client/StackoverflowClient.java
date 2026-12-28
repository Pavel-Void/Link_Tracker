package io.github.pavelvoid.linktracker.scrapper.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange
public interface StackoverflowClient {

    @GetExchange("/questions/{id}")
    StackoverflowQuestionsResponse getQuestion(
            @PathVariable long id, @RequestParam String site, @RequestParam String filter);

    @GetExchange("/questions/{id}/answers")
    StackoverflowAnswersResponse getAnswers(
            @PathVariable long id,
            @RequestParam String site,
            @RequestParam String filter,
            @RequestParam("page") int page,
            @RequestParam("fromdate") long fromDate);

    @GetExchange("/questions/{id}/comments")
    StackoverflowCommentsResponse getComments(
            @PathVariable long id,
            @RequestParam String site,
            @RequestParam String filter,
            @RequestParam("page") int page,
            @RequestParam("fromdate") long fromDate);

    record Owner(@JsonProperty("display_name") String displayName) {}

    record QuestionItem(
            @JsonProperty("question_id") Long questionId,
            @JsonProperty("title") String title,
            @JsonProperty("last_activity_date") Instant lastActivityDate) {}

    record AnswerItem(
            @JsonProperty("answer_id") Long answerId,
            @JsonProperty("creation_date") Instant creationDate,
            @JsonProperty("owner") Owner owner,
            @JsonProperty("body_markdown") String bodyMarkdown,
            @JsonProperty("body") String body) {}

    record CommentItem(
            @JsonProperty("comment_id") Long commentId,
            @JsonProperty("creation_date") Instant creationDate,
            @JsonProperty("owner") Owner owner,
            @JsonProperty("body_markdown") String bodyMarkdown,
            @JsonProperty("body") String body) {}

    record StackoverflowQuestionsResponse(List<QuestionItem> items) {}

    record StackoverflowAnswersResponse(
            List<AnswerItem> items,
            @JsonProperty("has_more") boolean hasMore) {
        public StackoverflowAnswersResponse(List<AnswerItem> items) {
            this(items, false);
        }
    }

    record StackoverflowCommentsResponse(
            List<CommentItem> items,
            @JsonProperty("has_more") boolean hasMore) {
        public StackoverflowCommentsResponse(List<CommentItem> items) {
            this(items, false);
        }
    }
}
