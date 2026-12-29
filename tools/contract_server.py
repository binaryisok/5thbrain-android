"""Loopback contract double for the release emulator. Never log requests."""

import secrets
import uuid

from aiohttp import web


def application():
    app = web.Application()
    account = {}
    access = secrets.token_urlsafe()
    uid = str(uuid.uuid4())

    async def register(request):
        body = await request.json()
        if (body.get("client_surface") != "android" or
                body.get("age_attested") is not True or
                not body.get("email") or not body.get("password")):
            raise web.HTTPBadRequest()
        account.update(email=body["email"], password=body["password"])
        return web.json_response({"accepted": True}, status=201)

    async def login(request):
        if not account or await request.json() != account:
            raise web.HTTPUnauthorized()
        return web.json_response({"access_token": access, "refresh_token": secrets.token_urlsafe()})

    async def me(request):
        if request.headers.get("Authorization") != f"Bearer {access}":
            raise web.HTTPUnauthorized()
        return web.json_response({"id": uid, "email": account["email"], "role": "student", "plan": "free"})

    async def logout(request):
        if request.headers.get("Authorization") != f"Bearer {access}":
            raise web.HTTPUnauthorized()
        account.clear()
        return web.Response(status=204)

    async def tutor(request):
        ws = web.WebSocketResponse()
        await ws.prepare(request)
        auth = await ws.receive_json()
        if auth.get("type") != "auth" or auth.get("access_token") != access:
            await ws.close(code=1008)
            return ws
        await ws.send_json({"type": "ready", "conversation_id": auth["conversation_id"]})
        turn = await ws.receive_json()
        if turn.get("type") != "text" or not turn.get("text"):
            await ws.close(code=1008)
            return ws
        mid = turn["client_message_id"]
        await ws.send_json({"type": "delta", "event_id": 1, "client_message_id": mid, "data": "Four"})
        await ws.send_json({"type": "done", "event_id": 2, "client_message_id": mid})
        async for _ in ws:
            await ws.close()
        return ws

    app.add_routes([
        web.post("/v1/auth/register", register),
        web.post("/v1/auth/login", login),
        web.get("/v1/auth/me", me),
        web.post("/v1/auth/logout", logout),
        web.get("/v1/tutor", tutor),
    ])
    return app


if __name__ == "__main__":
    web.run_app(application(), host="127.0.0.1", port=8080, access_log=None)
