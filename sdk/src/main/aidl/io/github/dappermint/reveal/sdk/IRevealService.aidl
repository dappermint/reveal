package io.github.dappermint.reveal.sdk;
import io.github.dappermint.reveal.sdk.IRevealListener;

// No package names, files, renderer JSON, shell commands, or privileged binders cross this API.
oneway interface IRevealService {
    void request(int version, int command, long id, in int[] sequence, IRevealListener listener);
}
