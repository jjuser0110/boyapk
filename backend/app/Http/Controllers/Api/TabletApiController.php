<?php

namespace App\Http\Controllers\Api;

use App\Http\Controllers\Controller;
use App\Models\Tablet;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\Support\Str;

/** Endpoints the tablet app calls. */
class TabletApiController extends Controller
{
    /** First start (or reinstall): the tablet gets a secret token. */
    public function register(Request $request): JsonResponse
    {
        $key = (string) config('tablets.register_key');
        if ($key === '' || ! hash_equals($key, (string) $request->header('X-Register-Key'))) {
            return response()->json(['message' => 'Invalid register key'], 403);
        }

        $data = $request->validate([
            'device_id' => ['required', 'string', 'max:64'],
            'model' => ['nullable', 'string', 'max:255'],
            'app_version' => ['nullable', 'string', 'max:20'],
        ]);

        $token = Str::random(48);

        $tablet = Tablet::firstOrNew(['device_id' => $data['device_id']]);
        $tablet->fill([
            'model' => $data['model'] ?? null,
            'app_version' => $data['app_version'] ?? null,
            'token_hash' => hash('sha256', $token),
            'last_seen_at' => now(),
            'ip' => $request->ip(),
        ]);
        if (! $tablet->exists) {
            $tablet->name = 'Tablet '.((int) Tablet::max('id') + 1);
        }
        $tablet->save();

        return response()->json([
            'token' => $token,
            'seq' => (int) $tablet->command_seq, // the app starts from here, so old commands aren't replayed
            'name' => $tablet->name,
        ]);
    }

    /** Called every few seconds: the tablet reports its screen and gets the latest command. */
    public function poll(Request $request): JsonResponse
    {
        $token = $request->bearerToken();
        $tablet = $token ? Tablet::where('token_hash', hash('sha256', $token))->first() : null;
        if (! $tablet) {
            return response()->json(['message' => 'Unknown tablet'], 401);
        }

        $data = $request->validate([
            'screen' => ['nullable', 'in:youtube,login,site'],
            'app_version' => ['nullable', 'string', 'max:20'],
        ]);

        $tablet->forceFill([
            'screen' => $data['screen'] ?? $tablet->screen,
            'app_version' => $data['app_version'] ?? $tablet->app_version,
            'last_seen_at' => now(),
            'ip' => $request->ip(),
        ])->save();

        $command = $tablet->pendingCommand();

        $response = [
            'command' => $command,
            'seq' => (int) $tablet->command_seq,
            'name' => $tablet->name,
        ];

        // Only hand over the FsMart login when there is a pending Connect, so the
        // password isn't sent on every check-in.
        if ($command === 'connect' && $tablet->hasSiteLogin()) {
            $response['login'] = [
                'username' => $tablet->site_username,
                'password' => $tablet->site_password,
            ];
        }

        return response()->json($response);
    }
}
