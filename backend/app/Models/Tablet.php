<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;

class Tablet extends Model
{
    /** A tablet counts as online if it checked in within this many seconds. */
    public const ONLINE_SECONDS = 15;

    /** Commands older than this are ignored (e.g. the tablet was offline when you clicked). */
    public const COMMAND_TTL_SECONDS = 60;

    protected $fillable = [
        'device_id', 'name', 'model', 'app_version', 'token_hash', 'screen',
        'site_username', 'site_password',
        'command', 'command_seq', 'command_at', 'last_seen_at', 'ip',
    ];

    protected $hidden = ['token_hash', 'site_password'];

    protected function casts(): array
    {
        return [
            'command_at' => 'datetime',
            'last_seen_at' => 'datetime',
            'site_password' => 'encrypted', // stored encrypted in the DB with the app key
        ];
    }

    public function hasSiteLogin(): bool
    {
        return filled($this->site_username) && filled($this->site_password);
    }

    public function isOnline(): bool
    {
        return $this->last_seen_at !== null
            && $this->last_seen_at->gt(now()->subSeconds(self::ONLINE_SECONDS));
    }

    public function sendCommand(string $command): void
    {
        $this->update([
            'command' => $command,
            'command_seq' => $this->command_seq + 1,
            'command_at' => now(),
        ]);
    }

    /** The command the tablet should act on now, or null if it is too old. */
    public function pendingCommand(): ?string
    {
        if ($this->command === null || $this->command_at === null) {
            return null;
        }

        return $this->command_at->gt(now()->subSeconds(self::COMMAND_TTL_SECONDS)) ? $this->command : null;
    }

    public function toPanelArray(): array
    {
        return [
            'id' => $this->id,
            'name' => $this->name,
            'model' => $this->model,
            'app_version' => $this->app_version,
            'screen' => $this->screen,
            'site_username' => $this->site_username,
            'has_login' => $this->hasSiteLogin(),
            'online' => $this->isOnline(),
            'last_seen' => $this->last_seen_at?->diffForHumans(),
            'ip' => $this->ip,
        ];
    }
}
