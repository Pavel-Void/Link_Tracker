package io.github.pavelvoid.linktracker.ai.client.huggingface;

public record HuggingFaceRequest(String inputs, Parameters parameters) {

    public record Parameters(int max_length, int min_length, boolean do_sample) {}
}
