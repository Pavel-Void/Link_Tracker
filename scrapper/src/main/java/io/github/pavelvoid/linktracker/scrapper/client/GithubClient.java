package io.github.pavelvoid.linktracker.scrapper.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange
public interface GithubClient {

    @GetExchange("/repos/{owner}/{repo}")
    GithubRepoResponse getRepository(@PathVariable String owner, @PathVariable String repo);

    @GetExchange("/repos/{owner}/{repo}/issues")
    ResponseEntity<List<GithubIssueResponse>> getIssues(
            @PathVariable String owner,
            @PathVariable String repo,
            @RequestParam("state") String state,
            @RequestParam("since") String sinceIso,
            @RequestParam("page") int page,
            @RequestParam("per_page") int pageSize);

    @GetExchange("/repos/{owner}/{repo}/pulls")
    ResponseEntity<List<GithubPullResponse>> getPulls(
            @PathVariable String owner,
            @PathVariable String repo,
            @RequestParam("state") String state,
            @RequestParam("sort") String sort,
            @RequestParam("direction") String direction,
            @RequestParam("page") int page,
            @RequestParam("per_page") int pageSize);

    record GithubRepoResponse(
            @JsonProperty("updated_at") Instant updatedAt,
            @JsonProperty("pushed_at") Instant pushedAt,
            String visibility) {}

    record GithubUser(@JsonProperty("login") String login) {}

    record GithubIssueResponse(
            @JsonProperty("id") Long id,
            @JsonProperty("title") String title,
            @JsonProperty("body") String body,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("user") GithubUser user,
            @JsonProperty("pull_request") Object pullRequest) {}

    record GithubPullResponse(
            @JsonProperty("id") Long id,
            @JsonProperty("title") String title,
            @JsonProperty("body") String body,
            @JsonProperty("created_at") Instant createdAt,
            @JsonProperty("user") GithubUser user) {}
}
