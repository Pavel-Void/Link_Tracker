package backend.academy.linktracker.scrapper.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange(url = "https://api.github.com")
public interface GithubClient {

    @GetExchange("/repos/{owner}/{repo}")
    GithubRepoResponse getRepository(
            @org.springframework.web.bind.annotation.PathVariable String owner,
            @org.springframework.web.bind.annotation.PathVariable String repo);

    record GithubRepoResponse(
            @JsonProperty("updated_at") Instant updatedAt,
            @JsonProperty("pushed_at") Instant pushedAt) {}
}
