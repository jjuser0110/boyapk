<?php

use App\Http\Controllers\Auth\LoginController;
use App\Http\Controllers\TabletController;
use Illuminate\Support\Facades\Route;

Route::middleware('guest')->group(function () {
    Route::get('/login', [LoginController::class, 'show'])->name('login');
    Route::post('/login', [LoginController::class, 'login'])->middleware('throttle:10,1');
});

Route::middleware('auth')->group(function () {
    Route::post('/logout', [LoginController::class, 'logout'])->name('logout');

    Route::get('/', fn () => redirect()->route('tablets.index'));
    Route::get('/tablets', [TabletController::class, 'index'])->name('tablets.index');
    Route::get('/tablets/data', [TabletController::class, 'data'])->name('tablets.data');
    Route::post('/tablets/connect-all', [TabletController::class, 'connectAll'])->name('tablets.connectAll');
    Route::post('/tablets/close-all', [TabletController::class, 'closeAll'])->name('tablets.closeAll');
    Route::post('/tablets/{tablet}/connect', [TabletController::class, 'connect'])->name('tablets.connect');
    Route::post('/tablets/{tablet}/close', [TabletController::class, 'close'])->name('tablets.close');
    Route::patch('/tablets/{tablet}', [TabletController::class, 'rename'])->name('tablets.rename');
    Route::post('/tablets/{tablet}/login', [TabletController::class, 'setLogin'])->name('tablets.setLogin');
    Route::delete('/tablets/{tablet}', [TabletController::class, 'destroy'])->name('tablets.destroy');
});
