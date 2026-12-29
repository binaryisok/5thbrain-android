FROM python:3.13-alpine@sha256:2dafa4c95926379dcc636436837cce19e084c7c42cf65f141e011529febca06e
WORKDIR /srv
COPY tools/serve_apk.py .
COPY --chmod=444 app/build/outputs/apk/debug/app-debug.apk .
USER 65534:65534
ENV PORT=8080
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=3s --start-period=3s \
    CMD wget -qO- "http://127.0.0.1:${PORT}/health" || exit 1
CMD ["python", "-B", "serve_apk.py"]
