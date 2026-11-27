<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('tablets', function (Blueprint $table) {
            // The FsMart account the tablet signs in with on Connect.
            $table->string('site_username')->nullable()->after('screen');
            $table->text('site_password')->nullable()->after('site_username'); // stored encrypted
        });
    }

    public function down(): void
    {
        Schema::table('tablets', function (Blueprint $table) {
            $table->dropColumn(['site_username', 'site_password']);
        });
    }
};
