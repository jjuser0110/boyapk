<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::create('tablets', function (Blueprint $table) {
            $table->id();
            $table->string('device_id', 64)->unique();        // random id the app creates on first start
            $table->string('name')->nullable();               // label you give it, e.g. "Counter 1"
            $table->string('model')->nullable();              // tablet model reported by the app
            $table->string('app_version', 20)->nullable();
            $table->string('token_hash', 64)->unique();       // sha256 of the tablet's secret token
            $table->string('screen', 20)->default('youtube'); // what it shows now: youtube | login | site
            $table->string('command', 20)->nullable();        // last command sent: connect | close
            $table->unsignedInteger('command_seq')->default(0);
            $table->timestamp('command_at')->nullable();
            $table->timestamp('last_seen_at')->nullable();
            $table->string('ip', 45)->nullable();
            $table->timestamps();
        });
    }

    public function down(): void
    {
        Schema::dropIfExists('tablets');
    }
};
