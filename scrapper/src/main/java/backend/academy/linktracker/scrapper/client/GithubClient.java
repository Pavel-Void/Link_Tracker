package backend.academy.linktracker.scrapper.client;

import backend.academy.linktracker.scrapper.properties.GithubProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
public class GithubClient {

    private static final String BASE_URL = "https://api.github.com";

    private final RestClient restClient;

    public GithubClient(GithubProperties properties) {
        this.restClient = RestClient.builder()
            .baseUrl(BASE_URL)
            .defaultHeader("Authorization", "Bearer " + properties.getToken())
            .defaultHeader("Accept", "application/vnd.github+json")
            .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
            .build();
    }

    public Instant getRepositoryLastUpdated(String owner, String repo) {
        try {
            log.atInfo()
                .addKeyValue("event", "github_check")
                .addKeyValue("owner", owner)
                .addKeyValue("repo", repo)
                .log("Проверка обновлений GitHub репозитория");

            GithubRepoResponse response = restClient.get()
                .uri("/repos/{owner}/{repo}", owner, repo)
                .retrieve()
                .body(GithubRepoResponse.class);
            return response != null ? response.updatedAt() : null;
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound e) {
            log.atWarn()
                .addKeyValue("event", "github_not_found")
                .addKeyValue("owner", owner)
                .addKeyValue("repo", repo)
                .log("Репозиторий не найден или нет доступа");
            return null;
        } catch (org.springframework.web.client.HttpClientErrorException.Unauthorized e) {
            log.atError()
                .addKeyValue("event", "github_unauthorized")
                .log("Неверный или отсутствующий GitHub токен");
            return null;
        }
    }

    public record GithubRepoResponse(
        @JsonProperty("updated_at") Instant updatedAt,
        @JsonProperty("pushed_at") Instant pushedAt
    ) {}
}
