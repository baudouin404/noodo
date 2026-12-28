/**
 * Client HTTP centralise enveloppant HttpClient.
 * Prefixe les appels par /api/v1, active withCredentials pour le cookie de rafraichissement et gere parametres, JSON, blobs, multipart et idempotence.
 * Proprietes / signaux utilises : `http`.
 */

import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { idempotencyHeaders } from './idempotency';

@Injectable({ providedIn: 'root' })
export class ApiClient {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1';

  // Toutes les requetes ciblent /api/v1 et envoient le cookie HttpOnly de rafraichissement (withCredentials).
  get<T>(path: string, params?: Record<string, string | number | boolean | undefined>): Observable<T> {
    let httpParams = new HttpParams();
    if (params) {
      for (const [k, v] of Object.entries(params)) {
        if (v !== undefined) {
          httpParams = httpParams.set(k, String(v));
        }
      }
    }
    return this.http.get<T>(`${this.baseUrl}${path}`, { params: httpParams, withCredentials: true });
  }

  getBlob(path: string): Observable<Blob> {
    return this.http.get(`${this.baseUrl}${path}`, { responseType: 'blob', withCredentials: true });
  }

  // POST avec en-tete Idempotency-Key optionnel (obligatoire pour les creations/synchronisations cote serveur).
  post<T>(path: string, body: unknown, idempotencyKey?: string): Observable<T> {
    const headers: HttpHeaders = idempotencyKey ? idempotencyHeaders(idempotencyKey) : new HttpHeaders();
    return this.http.post<T>(`${this.baseUrl}${path}`, body, { headers, withCredentials: true });
  }

  // Envoi multipart (pieces jointes PDF, photos) : Content-Type gere automatiquement par le navigateur.
  postForm<T>(path: string, formData: FormData): Observable<T> {
    return this.http.post<T>(`${this.baseUrl}${path}`, formData, { withCredentials: true });
  }

  put<T>(path: string, body: unknown): Observable<T> {
    return this.http.put<T>(`${this.baseUrl}${path}`, body, { withCredentials: true });
  }

  delete<T>(path: string): Observable<T> {
    return this.http.delete<T>(`${this.baseUrl}${path}`, { withCredentials: true });
  }
}
