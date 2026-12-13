package io.github.dappermint.reveal.sdk;

// One callback binder per client session. The host watches its lifetime.
oneway interface IRevealListener {
    void onEvent(long id, int status, int channels);
}
