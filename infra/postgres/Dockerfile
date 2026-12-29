# PostgreSQL with pgvector, which stores and compares text vectors.
# Built on the image we already used, because its data folder must keep working: another
# base system sorts text differently, which would silently break existing indexes.
FROM postgres:17-alpine AS build
RUN apk add --no-cache build-base curl
RUN curl -fsSL https://github.com/pgvector/pgvector/archive/refs/tags/v0.8.7.tar.gz | tar xz -C /tmp
RUN cd /tmp/pgvector-0.8.7 && make with_llvm=no OPTFLAGS="" && make install with_llvm=no DESTDIR=/out

FROM postgres:17-alpine
COPY --from=build /out/ /
