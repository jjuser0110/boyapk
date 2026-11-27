<?php

use App\Http\Controllers\Api\TabletApiController;
use Illuminate\Support\Facades\Route;

// Called by the tablet app.
Route::post('/tablets/register', [TabletApiController::class, 'register'])->middleware('throttle:20,1');
Route::post('/tablets/poll', [TabletApiController::class, 'poll'])->middleware('throttle:120,1');
