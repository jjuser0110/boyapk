<?php

namespace App\Http\Controllers;

use App\Models\Tablet;
use Illuminate\Http\JsonResponse;
use Illuminate\Http\Request;
use Illuminate\View\View;

/** The admin page that lists tablets and sends Connect / Close. */
class TabletController extends Controller
{
    public function index(): View
    {
        return view('tablets.index');
    }

    public function data(): JsonResponse
    {
        return response()->json(
            Tablet::orderBy('id')->get()->map->toPanelArray()->values()
        );
    }

    public function connect(Tablet $tablet): JsonResponse
    {
        $tablet->sendCommand('connect');

        return response()->json(['ok' => true]);
    }

    public function close(Tablet $tablet): JsonResponse
    {
        $tablet->sendCommand('close');

        return response()->json(['ok' => true]);
    }

    public function connectAll(): JsonResponse
    {
        Tablet::all()->each->sendCommand('connect');

        return response()->json(['ok' => true]);
    }

    public function closeAll(): JsonResponse
    {
        Tablet::all()->each->sendCommand('close');

        return response()->json(['ok' => true]);
    }

    public function rename(Request $request, Tablet $tablet): JsonResponse
    {
        $data = $request->validate(['name' => ['required', 'string', 'max:100']]);
        $tablet->update(['name' => $data['name']]);

        return response()->json(['ok' => true]);
    }

    public function destroy(Tablet $tablet): JsonResponse
    {
        $tablet->delete();

        return response()->json(['ok' => true]);
    }
}
